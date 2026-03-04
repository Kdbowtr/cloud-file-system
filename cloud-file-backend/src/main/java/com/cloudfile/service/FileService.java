package com.cloudfile.service;

import com.cloudfile.config.FileConfig;
import com.cloudfile.dto.QualityOption;
import com.cloudfile.entity.FileInfo;
import com.cloudfile.entity.User;
import com.cloudfile.entity.Folder;
import com.cloudfile.repository.FileInfoRepository;
import com.cloudfile.repository.FolderRepository;
import com.cloudfile.repository.UserRepository;
import com.cloudfile.dto.response.FileUploadResponse;
import com.cloudfile.util.MimeTypeCategoryUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;


@Slf4j
@Service
public class FileService {

    @Autowired
    private FileConfig fileConfig;
    
    @Autowired
    private MediaTranscodeService transcodeService;
    @Autowired
    private FileInfoRepository fileInfoRepository;

    @Autowired
    private UserRepository userRepository;

    @Value("${file.upload-dir}/")
    private String uploadDir;
    @Autowired
    private FolderRepository folderRepository;

    
    // 更新文件访问时间
    public void setAccessAt(Long fileId,User user){
        FileInfo fileInfo = fileInfoRepository.findByIdAndOwnerAndIsDeletedFalse(fileId, user).orElseThrow(() -> new RuntimeException("文件不存在"));
        fileInfo.setAccessedAt(LocalDateTime.now());
        fileInfoRepository.save(fileInfo);
    }
    // 根据用户名获取用户
    public User getUserByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("用户不存在: " + username));
    }


    // 根据文件Id和用户名获取文件
    public FileInfo getFileByIdAndOwner(Long fileId, User user) {
        return fileInfoRepository.findByIdAndOwnerAndIsDeletedFalse(fileId,user).orElseThrow(()->new RuntimeException("文件不存在"));
    }

    public Path getUserUploadPath(User user) throws IOException{
        String userDirName = "user_"+user.getId()+"_"+user.getUsername();
        Path userPath = Paths.get(uploadDir, userDirName);

        if (!Files.exists(userPath)) {
            Files.createDirectory(userPath);
            System.out.println("✅ 创建用户目录: " + userPath.toString());
        }
        return userPath;
    }

    // ==================== 文件上传====================
    @Transactional
    public FileUploadResponse uploadFile(MultipartFile file, User user, Long folderId) throws Exception {
        System.out.println("========== 文件上传开始 ==========");
        System.out.println("用户: " + user.getUsername());
        System.out.println("文件名: " + file.getOriginalFilename());
        System.out.println("文件大小: " + file.getSize() + " 字节");

        // 计算文件MD5
        String md5 = calculateMD5(file.getInputStream());
        System.out.println("文件MD5: " + md5);

        // 修复：检查是否可以秒传（只检查未删除的文件）
        Optional<FileInfo> existingFile = fileInfoRepository
                .findByMd5AndOwnerAndIsDeletedFalseAndFolderId(md5, user,folderId);

        if (existingFile.isPresent()) {
            System.out.println("文件已存在，秒传失败");
            System.out.println("================================");
            throw new RuntimeException(file.getOriginalFilename()+"已存在，秒传失败");

        }
        // 检查存储空间
        long currentUsed = user.getStorageUsed() != null ? user.getStorageUsed() : 0L;
        long storageLimit = user.getStorageLimit() != null ? user.getStorageLimit() : 53687091200L;

        System.out.println("当前已用空间: " + currentUsed + " 字节");
        System.out.println("存储限制: " + storageLimit + " 字节");

        if (currentUsed + file.getSize() > storageLimit) {
            System.out.println("❌ 存储空间不足");
            System.out.println("================================");
            throw new RuntimeException("存储空间不足");
        }
        Folder folder;
        if (folderId != null) {
            folder = folderRepository.findByIdAndOwnerAndIsDeletedFalse(folderId, user)
                    .orElseThrow(() -> new RuntimeException("文件夹不存在"));
        }else {
            folder = null;
        }

        // 获取用户专属目录
        Path userUploadPath = getUserUploadPath(user);

        // 生成存储文件名
        String storedName = UUID.randomUUID().toString() + getFileExtension(file.getOriginalFilename());

        // 保存文件到用户目录
        Path filePath = userUploadPath.resolve(storedName);
        Files.copy(file.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);

        System.out.println("✅ 文件已保存到: " + filePath.toString());

        // 保存文件信息到数据库
        FileInfo fileInfo = new FileInfo();
        fileInfo.setFileName(file.getOriginalFilename());
        fileInfo.setStoredName(storedName);
        fileInfo.setFileType(file.getContentType());
        fileInfo.setFileSize(file.getSize());
        fileInfo.setFilePath(filePath.toString());
        fileInfo.setMd5(md5);
        fileInfo.setOwner(user);
        fileInfo.setFolder(folder);

        fileInfoRepository.save(fileInfo);
        System.out.println("✅ 文件信息已保存到数据库，ID: " + fileInfo.getId());

        // 更新用户存储空间
        user.setStorageUsed(currentUsed + file.getSize());
        userRepository.save(user);

        System.out.println("✅ 用户存储空间已更新: " + user.getStorageUsed() + " 字节");
        System.out.println("================================");

        return new FileUploadResponse(
                fileInfo.getId(),
                fileInfo.getFileName(),
                fileInfo.getFileSize(),
                "文件上传成功"
        );
    }

    @Transactional
    public FileUploadResponse saveChunkMergedFile(
            String fileName,
            String fileMd5,
            String fileType,
            Long fileSize,
            Path mergedFilePath,
            User user,
            Long folderId
    ) throws Exception {
        if (mergedFilePath == null || !Files.exists(mergedFilePath)) {
            throw new RuntimeException("合并文件不存在");
        }

        long actualFileSize = fileSize != null ? fileSize : Files.size(mergedFilePath);

        Optional<FileInfo> existingFile = fileInfoRepository
                .findByMd5AndOwnerAndIsDeletedFalseAndFolderId(fileMd5, user, folderId);
        if (existingFile.isPresent()) {
            throw new RuntimeException(fileName + "已存在，秒传失败");
        }

        long currentUsed = user.getStorageUsed() != null ? user.getStorageUsed() : 0L;
        long storageLimit = user.getStorageLimit() != null ? user.getStorageLimit() : 53687091200L;
        if (currentUsed + actualFileSize > storageLimit) {
            throw new RuntimeException("存储空间不足");
        }

        Folder folder;
        if (folderId != null) {
            folder = folderRepository.findByIdAndOwnerAndIsDeletedFalse(folderId, user)
                    .orElseThrow(() -> new RuntimeException("文件夹不存在"));
        } else {
            folder = null;
        }

        Path userUploadPath = getUserUploadPath(user);
        String storedName = UUID.randomUUID().toString() + getFileExtension(fileName);
        Path targetPath = userUploadPath.resolve(storedName);
        Files.move(mergedFilePath, targetPath, StandardCopyOption.REPLACE_EXISTING);

        String finalFileType = (fileType == null || fileType.isBlank())
                ? "application/octet-stream"
                : fileType;

        FileInfo fileInfo = new FileInfo();
        fileInfo.setFileName(fileName);
        fileInfo.setStoredName(storedName);
        fileInfo.setFileType(finalFileType);
        fileInfo.setFileSize(actualFileSize);
        fileInfo.setFilePath(targetPath.toString());
        fileInfo.setMd5(fileMd5);
        fileInfo.setOwner(user);
        fileInfo.setFolder(folder);
        fileInfoRepository.save(fileInfo);

        user.setStorageUsed(currentUsed + actualFileSize);
        userRepository.save(user);

        return new FileUploadResponse(
                fileInfo.getId(),
                fileInfo.getFileName(),
                fileInfo.getFileSize(),
                "文件上传成功"
        );
    }

    // 文件下载
    public File downloadFile(Long fileId, User user) {
        FileInfo fileInfo = fileInfoRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("文件不存在"));

        if (!fileInfo.getOwner().getId().equals(user.getId()) && !fileInfo.getIsShared()) {
            throw new RuntimeException("无权限访问该文件");
        }
        log.debug("用户 {} 下载文件: {} (ID: {}) 文件路径: {}", user.getUsername(), fileInfo.getFileName(), fileInfo.getId(), fileInfo.getFilePath());
        String fullFilePath = fileConfig.getFullFilePath(fileInfo.getFilePath());
        File file = new File(fullFilePath);
        
        if (!file.exists()) {
            throw new RuntimeException("文件实际路径不存在: " + file.getPath());
        }
        System.out.println(fileInfo.getFileName()+"下载成功！！");
        return file;
    }

    // 重命名文件
    @Transactional
    public Boolean renameFile(Long folderId, Long fileId, String newName, User owner) {
        System.out.println("========== 重命名文件 ==========");
        System.out.println("父文件夹ID: " + folderId);
        System.out.println("文件夹ID: " + fileId);
        System.out.println("新名称: " + newName);

        // 待更名文件
        FileInfo file = fileInfoRepository.findByIdAndOwnerAndIsDeletedFalse(fileId, owner)
                .orElseThrow(() -> new RuntimeException("文件不存在"));

        List<FileInfo> files = fileInfoRepository.findByOwnerAndFolderIdAndIsDeletedFalse(owner, folderId);

        // 判断是否存在重名文件夹
        for (FileInfo f : files) {
            String existingFolderName = f.getFileName();
            System.out.println(existingFolderName);

            if (existingFolderName.equals(newName.trim())) {
                // 抛出具体的异常，包含明确的错误信息，便于问题排查
                System.out.println("重命名失败: 文件名重复");
                throw new RuntimeException("重命名失败: 文件名重复");
            }
        }
        System.out.println("原名称: " + file.getFileName());
        file.setFileName(newName);

        fileInfoRepository.save(file);
        System.out.println("✅ 重命名成功");
        System.out.println("================================");

        return true;
    }



    // 完全删除文件
    @Transactional
    public void deleteSingleFile(Long fileId,User user){

        FileInfo fileInfo = fileInfoRepository.findByIdAndOwnerAndIsDeletedTrue(fileId,user).orElseThrow(() -> new RuntimeException("文件不存在"));

        // 物理删除
        File physicalFile = new File(fileInfo.getFilePath());
        if (physicalFile.exists()) {
            if (physicalFile.delete()) {
                System.out.println("✅ 物理文件已删除");
            } else {
                throw new RuntimeException("文件删除失败");
            }
        } else {
            System.out.println("⚠️ 物理文件不存在");
        }

        long totalFreedSpace = fileInfo.getFileSize();
        // 删除数据库内容
        fileInfoRepository.delete(fileInfo);
        System.out.println("删除文件成功: "+fileInfo.getFileName());
        if (totalFreedSpace > 0) {
            long currentUsed = user.getStorageUsed() != null ? user.getStorageUsed() : 0L;
            long newUsed = Math.max(0, currentUsed - totalFreedSpace);
            user.setStorageUsed(newUsed);
            userRepository.save(user);
            log.info("💾 释放存储空间: {}", formatFileSize(totalFreedSpace));
        }
    }
    // ==================== 辅助方法 ====================

    /**
     * 格式化文件大小
     */
    private String formatFileSize(long size) {
        if (size < 0) {
            return "未知";
        }

        if (size < 1024) {
            return size + " B";
        } else if (size < 1024 * 1024) {
            return String.format("%.2f KB", size / 1024.0);
        } else if (size < 1024 * 1024 * 1024) {
            return String.format("%.2f MB", size / (1024.0 * 1024));
        } else {
            return String.format("%.2f GB", size / (1024.0 * 1024 * 1024));
        }
    }


    // 获取用户已分享的文件
    public List<FileInfo> getSharedFiles(User user) {
        return fileInfoRepository.findByOwnerAndIsSharedAndIsDeletedFalse(user,true);
    }

    // 生成分享链接
    public String shareFile(Long fileId, User user, Integer expireDays) throws Exception {
        FileInfo fileInfo = fileInfoRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("文件不存在"));

        if (!fileInfo.getOwner().getId().equals(user.getId())) {
            throw new RuntimeException("无权限分享该文件");
        }

        String shareCode = UUID.randomUUID().toString().substring(0, 8);
        fileInfo.setIsShared(true);
        fileInfo.setShareCode(shareCode);

        if (expireDays != null && expireDays > 0) {
            fileInfo.setShareExpireTime(LocalDateTime.now().plusDays(expireDays));
        }

        fileInfoRepository.save(fileInfo);

        return shareCode;
    }

    // 通过分享码获取文件
    public FileInfo getFileByShareCode(String shareCode) {
        FileInfo fileInfo = fileInfoRepository.findByShareCodeAndIsDeletedFalse(shareCode)
                .orElseThrow(() -> new RuntimeException("分享链接不存在或已失效"));

        // 检查分享是否过期
        if (fileInfo.getShareExpireTime() != null &&
                LocalDateTime.now().isAfter(fileInfo.getShareExpireTime())) {
            throw new RuntimeException("分享链接已过期");
        }

        return fileInfo;
    }

    public FileInfo getFileById(Long fileId) {
        return fileInfoRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("文件不存在"));
    }

    public File getPhysicalFile(FileInfo fileInfo) {
        String fullFilePath = fileConfig.getFullFilePath(fileInfo.getFilePath());
        File file = new File(fullFilePath);
        if (!file.exists()) {
            throw new RuntimeException("文件实际路径不存在: " + file.getPath());
        }
        return file;
    }

    // 获取最近使用文件
    public List<FileInfo> getRecentFile(User user) {
        LocalDateTime sevenDaysAgo = LocalDateTime.now().minus(7, ChronoUnit.DAYS).truncatedTo(ChronoUnit.DAYS);

        return fileInfoRepository.findByOwnerAndIsDeletedFalseAndAccessedAtBetween(user,sevenDaysAgo,LocalDateTime.now());

    }

    // 搜索文件和文件夹
    public List<FileInfo> searchFiles(String keyword, User user, Long folderId) {
        return fileInfoRepository.searchFiles(keyword, user.getId(), folderId);
    }

    /**
     * 获取指定清晰度的媒体文件
     */
    public File getMediaFile(Long fileId, String quality, User user) throws IOException {
        // 1. 获取原始文件

        FileInfo fileEntity = getFileEntityById(fileId, user);
        File originalFile = getOriginalFile(fileEntity);
        // 2. 检查文件类型
        String fileName = fileEntity.getFileName().toLowerCase();
        boolean isVideo = isVideoFile(fileName);
        boolean isAudio = isAudioFile(fileName);

        if (!isVideo && !isAudio) {
            throw new IllegalArgumentException("不支持的媒体类型");
        }

        // 3. 获取指定清晰度的文件
        return transcodeService.getMediaFile(originalFile, quality, isVideo);
    }

    /**
     * 获取可用清晰度列表
     */
    public List<QualityOption> getAvailableQualities(Long fileId, User user) {
        try {
            // 1. 获取原始文件
            FileInfo fileEntity = getFileEntityById(fileId, user);
            File originalFile = getOriginalFile(fileEntity);

            // 2. 检查文件类型
            String fileName = fileEntity.getFileName().toLowerCase();

            if (isVideoFile(fileName)) {
                return transcodeService.getVideoQualities(originalFile);
            } else if (isAudioFile(fileName)) {
                return transcodeService.getAudioQualities(originalFile);
            } else {
                return Collections.singletonList(QualityOption.builder()
                        .value("original")
                        .label("原文件")
                        .fileSize(originalFile.length())
                        .available(true)
                        .priority(1)
                        .build());
            }
        } catch (Exception e) {
            log.error("获取清晰度列表失败", e);
            return Collections.emptyList();
        }
    }

    /**
     * 判断是否为视频文件
     */
    private boolean isVideoFile(String fileName) {
        String[] videoExtensions = {".mp4", ".avi", ".mov", ".wmv", ".flv", ".mkv", ".webm"};
        for (String ext : videoExtensions) {
            if (fileName.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断是否为音频文件
     */
    private boolean isAudioFile(String fileName) {
        String[] audioExtensions = {".mp3", ".wav", ".flac", ".aac", ".m4a", ".ogg"};
        for (String ext : audioExtensions) {
            if (fileName.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 根据文件ID和用户获取文件实体（需要权限检查）
     */
    private FileInfo getFileEntityById(Long fileId, User user) {
        // TODO: 实现权限检查逻辑
        // 这里需要你根据实际的数据库结构实现
        FileInfo file = fileInfoRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("文件不存在"));

        // 权限检查
        if (!file.getOwner().getId().equals(user.getId())) {
            throw new RuntimeException("无权访问此文件");
        }

        return file;
    }

    /**
     * 获取原始文件对象
     */
    private File getOriginalFile(FileInfo fileEntity) {
        // TODO: 根据你的文件存储方式实现
        // 这里假设你有一个文件存储路径
        String filePath = fileEntity.getFilePath(); // 或者其他获取路径的方式
        File file = new File(filePath);

        if (!file.exists()) {
            throw new RuntimeException("文件不存在");
        }

        return file;
    }

    // 按类型获取文件
    public List<FileInfo> getCategoryFile(User user,String type) {
        List<FileInfo> files=null;
        if (type.equals("document")){
            Set<String> documentMimeTypes = MimeTypeCategoryUtils.getMimeTypesByCategory("document");
            files = fileInfoRepository.findByUserIdAndIsDeletedFalseAndCategoryIn(user,documentMimeTypes);
        }

        if (type.equals("video")){
            Set<String> videoMimeTypes = MimeTypeCategoryUtils.getMimeTypesByCategory("video");
            files =  fileInfoRepository.findByUserIdAndIsDeletedFalseAndCategoryIn(user,videoMimeTypes);
        }
        if (type.equals("image")){
            Set<String> imageMimeTypes = MimeTypeCategoryUtils.getMimeTypesByCategory("image");
            files =  fileInfoRepository.findByUserIdAndIsDeletedFalseAndCategoryIn(user,imageMimeTypes);
        }

        if (type.equals("archive")){
            Set<String> archiveMimeTypes = MimeTypeCategoryUtils.getMimeTypesByCategory("archive");
            files =  fileInfoRepository.findByUserIdAndIsDeletedFalseAndCategoryIn(user,archiveMimeTypes);
        }

        if (type.equals("audio")){
            Set<String> audioMimeTypes = MimeTypeCategoryUtils.getMimeTypesByCategory("audio");
            files =  fileInfoRepository.findByUserIdAndIsDeletedFalseAndCategoryIn(user,audioMimeTypes);
        }
        if (type.equals("other")){
            Set<String> allCategorizedMimes = MimeTypeCategoryUtils.getAllCategorizedMimes();

            files =  fileInfoRepository.findByOwnerAndIsDeletedFalseAndFileTypeNotIn(user,allCategorizedMimes);
        }

        System.out.println(files.size());

        return files;
    }


    /**
     * 批量上传文件（支持文件夹结构）
     */
    @Transactional
    public Map<String, Object> uploadFileWithPath(
            MultipartFile file,
            String relativePath,  // 相对路径，如 "folder1/folder2/file.txt"
            User user,
            Long rootFolderId
    ) throws Exception {

        log.info("上传文件: {} 到路径: {}", file.getOriginalFilename(), relativePath);

        // 解析路径，创建文件夹结构
        Long targetFolderId = rootFolderId;

        if (relativePath != null && !relativePath.isEmpty()) {
            String[] pathParts = relativePath.split("/");

            // 如果有多级目录，需要创建文件夹
            if (pathParts.length > 1) {
                for (int i = 0; i < pathParts.length - 1; i++) {
                    String folderName = pathParts[i];

                    // 查找或创建文件夹
                    targetFolderId = findOrCreateFolder(folderName, targetFolderId, user);
                }
            }
        }

        // 上传文件到目标文件夹
        FileUploadResponse response = uploadFile(file, user, targetFolderId);

        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("fileName", file.getOriginalFilename());
        result.put("relativePath", relativePath);
        result.put("fileId", response.getFileId());

        return result;
    }

    /**
     * 查找或创建文件夹
     */
    private Long findOrCreateFolder(String folderName, Long parentId, User owner) {
        // 查找是否已存在
        List<Folder> existingFolders = parentId == null
                ? folderRepository.findByOwnerAndParentIsNullAndIsDeletedFalse(owner)
                : folderRepository.findByOwnerAndParentIdAndIsDeletedFalse(owner, parentId);

        Optional<Folder> existing = existingFolders.stream()
                .filter(f -> f.getFolderName().equals(folderName))
                .findFirst();

        if (existing.isPresent()) {
            return existing.get().getId();
        }


        // 不存在则创建
        Folder newFolder = folderRepository.save(Folder.builder()
                .folderName(folderName)
                .owner(owner)
                .parent(parentId != null ? folderRepository.findById(parentId).orElse(null) : null)
                .isDeleted(false)
                .createdAt(LocalDateTime.now())
                .build());

        return newFolder.getId();
    }
    // 获取用户根目录所有文件
    public List<FileInfo> getUserRootFiles(User user) {
        return fileInfoRepository.findByOwnerAndFolderIsNullAndIsDeletedFalse(user);
    }
    // 获取用户文件夹下的所有文件
    public List<FileInfo> getFolderFiles(User user,Long folderId) {
        return fileInfoRepository.findByOwnerAndFolderIdAndIsDeletedFalse(user,folderId);
    }
    // 获取用户存储空间
    public StorageInfo getStorageInfo(User user){
        long used = user.getStorageUsed() != null ? user.getStorageUsed() : 0L;
        long total = user.getStorageLimit() != null ? user.getStorageLimit() : 53687091200L;
        double percent = total > 0 ? (double) used / total * 100 : 0;
        return new StorageInfo(used,total,percent);
    }

    // 计算文件MD5
    public String calculateMD5(InputStream inputStream) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] buffer = new byte[8192];
        int read;
        while ((read = inputStream.read(buffer)) > 0) {
            md.update(buffer, 0, read);
        }
        byte[] digest = md.digest();
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    // 获取文件扩展名
    public String getFileExtension(String fileName) {
        int lastIndexOf = fileName.lastIndexOf(".");
        if (lastIndexOf == -1) {
            return "";
        }
        return fileName.substring(lastIndexOf);
    }
    public static class StorageInfo {
        private long used;
        private long total;
        private double percent;

        public StorageInfo(long used, long total, double percent) {
            this.used = used;
            this.total = total;
            this.percent = percent;
        }

        public long getUsed() {
            return used;
        }

        public long getTotal() {
            return total;
        }

        public double getPercent() {
            return percent;
        }
    }
}

