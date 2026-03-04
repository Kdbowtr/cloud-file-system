package com.cloudfile.service;

import com.cloudfile.entity.FileInfo;
import com.cloudfile.entity.User;
import com.cloudfile.entity.Folder;
import com.cloudfile.repository.FileInfoRepository;
import com.cloudfile.repository.FolderRepository;
import com.cloudfile.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

@Slf4j
@Service
public class FilePreviewService {

    @Autowired
    private FileInfoRepository fileInfoRepository;

    @Autowired
    private FolderRepository folderRepository;

    @Autowired
    private FolderService folderService;

    @Autowired
    private FileService fileService;

    @Autowired
    private UserRepository userRepository;

    // ==================== 文件类型判断相关 ====================

    private static final Map<String, String> FILE_TYPE_MAP = new HashMap<>();

    static {
        // 图片
        FILE_TYPE_MAP.put("jpg", "image");
        FILE_TYPE_MAP.put("jpeg", "image");
        FILE_TYPE_MAP.put("png", "image");
        FILE_TYPE_MAP.put("gif", "image");
        FILE_TYPE_MAP.put("bmp", "image");
        FILE_TYPE_MAP.put("webp", "image");
        FILE_TYPE_MAP.put("svg", "image");
        FILE_TYPE_MAP.put("ico", "image");

        // 视频
        FILE_TYPE_MAP.put("mp4", "video");
        FILE_TYPE_MAP.put("avi", "video");
        FILE_TYPE_MAP.put("mov", "video");
        FILE_TYPE_MAP.put("wmv", "video");
        FILE_TYPE_MAP.put("flv", "video");
        FILE_TYPE_MAP.put("mkv", "video");
        FILE_TYPE_MAP.put("webm", "video");

        // 音频
        FILE_TYPE_MAP.put("mp3", "audio");
        FILE_TYPE_MAP.put("wav", "audio");
        FILE_TYPE_MAP.put("flac", "audio");
        FILE_TYPE_MAP.put("aac", "audio");
        FILE_TYPE_MAP.put("m4a", "audio");
        FILE_TYPE_MAP.put("ogg", "audio");

        // PDF
        FILE_TYPE_MAP.put("pdf", "pdf");

        // Word
        FILE_TYPE_MAP.put("doc", "word");
        FILE_TYPE_MAP.put("docx", "word");

        // Excel
        FILE_TYPE_MAP.put("xls", "excel");
        FILE_TYPE_MAP.put("xlsx", "excel");

        // PowerPoint
        FILE_TYPE_MAP.put("ppt", "ppt");
        FILE_TYPE_MAP.put("pptx", "ppt");

        // 文本
        FILE_TYPE_MAP.put("txt", "text");
        FILE_TYPE_MAP.put("md", "text");
        FILE_TYPE_MAP.put("json", "text");
        FILE_TYPE_MAP.put("xml", "text");
        FILE_TYPE_MAP.put("csv", "text");
        FILE_TYPE_MAP.put("log", "text");
        FILE_TYPE_MAP.put("java", "text");
        FILE_TYPE_MAP.put("js", "text");
        FILE_TYPE_MAP.put("ts", "text");
        FILE_TYPE_MAP.put("jsx", "text");
        FILE_TYPE_MAP.put("tsx", "text");
        FILE_TYPE_MAP.put("vue", "text");
        FILE_TYPE_MAP.put("py", "text");
        FILE_TYPE_MAP.put("cpp", "text");
        FILE_TYPE_MAP.put("c", "text");
        FILE_TYPE_MAP.put("h", "text");
        FILE_TYPE_MAP.put("css", "text");
        FILE_TYPE_MAP.put("scss", "text");
        FILE_TYPE_MAP.put("html", "text");
        FILE_TYPE_MAP.put("yml", "text");
        FILE_TYPE_MAP.put("yaml", "text");
        FILE_TYPE_MAP.put("properties", "text");
        FILE_TYPE_MAP.put("sh", "text");
        FILE_TYPE_MAP.put("bat", "text");

        // 压缩文件
        FILE_TYPE_MAP.put("zip", "archive");
        FILE_TYPE_MAP.put("rar", "archive");
        FILE_TYPE_MAP.put("7z", "archive");
        FILE_TYPE_MAP.put("tar", "archive");
        FILE_TYPE_MAP.put("gz", "archive");
    }

    /**
     * 判断文件类型
     */
    public String getFileType(String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            return "unknown";
        }

        String ext = getExtension(fileName).toLowerCase();
        return FILE_TYPE_MAP.getOrDefault(ext, "unknown");
    }

    /**
     * 获取文件扩展名
     */
    private String getExtension(String fileName) {
        if (fileName == null || !fileName.contains(".")) {
            return "";
        }
        int lastDot = fileName.lastIndexOf('.');
        return lastDot > 0 && lastDot < fileName.length() - 1
                ? fileName.substring(lastDot + 1)
                : "";
    }

    /**
     * 获取文件的 Content-Type
     */
    public String getContentType(String fileName) {
        String ext = getExtension(fileName).toLowerCase();

        // 根据扩展名返回 MIME 类型
        switch (ext) {
            // 图片
            case "jpg":
            case "jpeg":
                return "image/jpeg";
            case "png":
                return "image/png";
            case "gif":
                return "image/gif";
            case "bmp":
                return "image/bmp";
            case "webp":
                return "image/webp";
            case "svg":
                return "image/svg+xml";
            case "ico":
                return "image/x-icon";

            // 视频
            case "mp4":
                return "video/mp4";
            case "avi":
                return "video/x-msvideo";
            case "mov":
                return "video/quicktime";
            case "wmv":
                return "video/x-ms-wmv";
            case "webm":
                return "video/webm";
            case "mkv":
                return "video/x-matroska";

            // 音频
            case "mp3":
                return "audio/mpeg";
            case "wav":
                return "audio/wav";
            case "ogg":
                return "audio/ogg";
            case "m4a":
                return "audio/mp4";
            case "aac":
                return "audio/aac";

            // PDF
            case "pdf":
                return "application/pdf";

            // Word
            case "doc":
                return "application/msword";
            case "docx":
                return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

            // Excel
            case "xls":
                return "application/vnd.ms-excel";
            case "xlsx":
                return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

            // PowerPoint
            case "ppt":
                return "application/vnd.ms-powerpoint";
            case "pptx":
                return "application/vnd.openxmlformats-officedocument.presentationml.presentation";

            // 文本
            case "txt":
                return "text/plain;charset=UTF-8";
            case "html":
                return "text/html;charset=UTF-8";
            case "css":
                return "text/css;charset=UTF-8";
            case "js":
                return "application/javascript;charset=UTF-8";
            case "json":
                return "application/json;charset=UTF-8";
            case "xml":
                return "application/xml;charset=UTF-8";
            case "csv":
                return "text/csv;charset=UTF-8";

            // 压缩文件
            case "zip":
                return "application/zip";
            case "rar":
                return "application/x-rar-compressed";
            case "7z":
                return "application/x-7z-compressed";
            case "tar":
                return "application/x-tar";
            case "gz":
                return "application/gzip";

            default:
                return "application/octet-stream";
        }
    }

    // ==================== ZIP 文件处理相关 ====================

    /**
     * 列出 ZIP 文件内容
     */
    public List<String> listZipContents(File file) {
        List<String> contents = new ArrayList<>();

        // 基础校验
        if (file == null || !file.exists() || !file.isFile() || !file.canRead()) {
            log.error("ZIP文件基础校验失败: {}", file == null ? "null" : file.getAbsolutePath());
            return contents;
        }

        log.info("读取ZIP文件: {}", file.getAbsolutePath());

        // 优先尝试 GBK 编码（解决 Windows 下中文名称问题）
        try (ZipFile zipFile = new ZipFile(file, Charset.forName("GBK"))) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String entryName = entry.getName();

                // 过滤空名称条目
                if (entryName == null || entryName.trim().isEmpty()) {
                    log.warn("跳过空名称的ZIP条目");
                    continue;
                }

                // 格式化条目信息
                long fileSize = entry.getSize();
                String sizeDesc = fileSize == -1 ? "未知大小" : formatFileSize(fileSize);
                String itemDesc = entryName + (entry.isDirectory() ? " (文件夹)" : " (" + sizeDesc + ")");
                contents.add(itemDesc);
            }
            log.info("GBK编码读取完成,共 {} 个有效条目", contents.size());

        } catch (ZipException e) {
            log.warn("GBK编码ZIP解析失败: {}, 尝试UTF-8", e.getMessage());

            // 尝试 UTF-8 编码重试（兼容 Linux/Mac 生成的 ZIP）
            try (ZipFile zipFile = new ZipFile(file, StandardCharsets.UTF_8)) {
                Enumeration<? extends ZipEntry> entries = zipFile.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String entryName = entry.getName();

                    if (entryName == null || entryName.trim().isEmpty()) {
                        continue;
                    }

                    long fileSize = entry.getSize();
                    String sizeDesc = fileSize == -1 ? "未知大小" : formatFileSize(fileSize);
                    String itemDesc = entryName + (entry.isDirectory() ? " (文件夹)" : " (" + sizeDesc + ")");
                    contents.add(itemDesc);
                }
                log.info("UTF-8编码读取成功,共 {} 个条目", contents.size());

            } catch (Exception e2) {
                log.error("UTF-8编码也解析失败: {}", e2.getMessage(), e2);
            }
        } catch (Exception e) {
            log.error("读取ZIP文件失败: {}", e.getMessage(), e);
        }

        return contents;
    }

    /**
     * 解压 ZIP 文件并同步到数据库
     * 文件夹：仅在数据库中创建层级结构
     * 文件：扁平化存储在用户物理目录，通过 folder 字段关联逻辑父文件夹
     */
    @Transactional(rollbackFor = Exception.class)
    public void extractZipAndSave(File zipFile, String originalFileName, User owner, Folder parentFolder)
            throws Exception {
        log.info("========== ZIP解压开始 ==========");
        log.info("🔍 原始文件名: {}", originalFileName);
        log.info("🔍 物理文件名: {}", zipFile.getName());

        // 创建解压根目录：原始文件名（不含扩展名）+ 时间戳
        String baseName = originalFileName.contains(".")
                ? originalFileName.substring(0, originalFileName.lastIndexOf("."))
                : originalFileName;
        String timestamp = String.valueOf(System.currentTimeMillis());
        String extractRootFolderName = baseName + "_" + timestamp;

        log.info("🔍 解压根目录名: {}", extractRootFolderName);

        // 创建解压的根文件夹（仅数据库记录）
        Long parentId = parentFolder != null ? parentFolder.getId() : null;
        Folder extractRootFolder = folderService.createFolder(extractRootFolderName, owner, parentId);
        log.info("✅ 创建解压根目录（数据库）: {} (ID: {})", extractRootFolderName, extractRootFolder.getId());

        // 获取用户的物理存储目录（所有文件扁平化存储在此）
        Path extractDir = fileService.getUserUploadPath(owner);
        log.info("📂 物理存储目录: {}", extractDir);

        // 优先尝试 GBK 编码
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFile), Charset.forName("GBK"))) {
            processZipEntries(zis, owner, extractRootFolder, extractDir);
            log.info("========== ZIP解压完成 (GBK编码) ==========");

        } catch (UnsupportedCharsetException | ZipException e) {
            log.warn("⚠️ GBK编码失败,尝试UTF-8: {}", e.getMessage());

            // 尝试 UTF-8 编码
            try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFile), StandardCharsets.UTF_8)) {
                processZipEntries(zis, owner, extractRootFolder, extractDir);
                log.info("========== ZIP解压完成 (UTF-8编码) ==========");
            }
        }
    }

    /**
     * 处理 ZIP 条目（统一处理方法）
     * 文件夹：仅在数据库中创建层级结构
     * 文件：扁平化存储在用户物理目录下，通过 folder 字段关联逻辑父文件夹
     */
    private void processZipEntries(ZipInputStream zis, User owner, Folder extractRoot, Path physicalDir)
            throws Exception {
        Map<String, Folder> folderCache = new HashMap<>();
        folderCache.put("", extractRoot); // 根目录缓存

        ZipEntry entry;
        while ((entry = zis.getNextEntry()) != null) {
            String entryName = entry.getName();
            log.debug("📦 处理ZIP条目: {}", entryName);

            if (entry.isDirectory()) {
                // ========== 处理文件夹：仅在数据库中创建 ==========
                String folderPath = entryName.endsWith("/")
                        ? entryName.substring(0, entryName.length() - 1)
                        : entryName;
                createFolderHierarchy(folderPath, owner, extractRoot, folderCache);
                log.debug("📁 数据库文件夹已创建: {}", folderPath);

            } else {
                // ========== 处理文件：扁平化物理存储 + 逻辑关联 ==========
                String fileName = new File(entryName).getName();
                String parentPath = getParentPath(entryName);

                // 确定文件的逻辑父文件夹（仅数据库关联）
                Folder targetFolder;
                if (parentPath != null && !parentPath.isEmpty()) {
                    // 文件在子文件夹中，需要先确保父文件夹在数据库中存在
                    targetFolder = createFolderHierarchy(parentPath, owner, extractRoot, folderCache);
                } else {
                    // 文件在压缩包根目录，直接关联到解压根目录
                    targetFolder = extractRoot;
                }

                // 保存文件：物理扁平化存储 + 逻辑关联到 targetFolder
                saveFileFromZip(zis, fileName, owner, targetFolder, physicalDir);
                log.debug("📄 文件已保存: {} -> 逻辑文件夹ID: {}", fileName, targetFolder.getId());
            }

            zis.closeEntry();
        }

        log.info("✅ ZIP解压完成，文件夹仅存在于数据库，所有文件扁平存储在: {}", physicalDir);
    }

    /**
     * 创建文件夹层级结构（仅在数据库中）
     * 不创建任何物理目录，只维护数据库中的 parent-child 关系
     */
    private Folder createFolderHierarchy(String folderPath, User user, Folder extractRoot,
                                         Map<String, Folder> folderCache) {
        // 检查缓存
        if (folderCache.containsKey(folderPath)) {
            return folderCache.get(folderPath);
        }

        String[] pathParts = folderPath.split("/");
        Folder currentParent = extractRoot; // 从解压根目录开始
        StringBuilder currentPath = new StringBuilder();

        for (String part : pathParts) {
            if (part == null || part.trim().isEmpty()) {
                continue;
            }

            if (currentPath.length() > 0) {
                currentPath.append("/");
            }
            currentPath.append(part);

            String pathKey = currentPath.toString();
            if (folderCache.containsKey(pathKey)) {
                currentParent = folderCache.get(pathKey);
            } else {
                // 仅在数据库中创建文件夹记录
                Long parentId = currentParent.getId();
                Folder newFolder = folderService.createFolder(part, user, parentId);
                folderCache.put(pathKey, newFolder);
                currentParent = newFolder;
                log.info("  📁 创建数据库文件夹: {} (父ID: {})", part, parentId);
            }
        }

        return currentParent;
    }

    /**
     * 从 ZIP 流中保存文件
     * 物理存储：扁平化存储在 physicalDir（用户上传目录）
     * 逻辑关联：通过 folder 字段关联到数据库中的父文件夹
     */
    private void saveFileFromZip(ZipInputStream zis, String fileName, User owner,
                                 Folder folder, Path physicalDir) throws Exception {
        // ========== 1. 读取 ZIP 中的文件内容 ==========
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int len;
        while ((len = zis.read(buffer)) > 0) {
            baos.write(buffer, 0, len);
        }
        byte[] fileContent = baos.toByteArray();
        long fileSize = fileContent.length;

        // ========== 2. 计算文件 MD5 ==========
        String md5 = fileService.calculateMD5(new ByteArrayInputStream(fileContent));

        // ========== 3. 检查存储空间 ==========
        long currentUsed = owner.getStorageUsed() != null ? owner.getStorageUsed() : 0L;
        long storageLimit = owner.getStorageLimit() != null ? owner.getStorageLimit() : 53687091200L; // 50GB

        if (currentUsed + fileSize > storageLimit) {
            throw new RuntimeException("存储空间不足,无法继续解压。已用: " + formatFileSize(currentUsed) +
                    ", 限制: " + formatFileSize(storageLimit));
        }

        // ========== 4. 生成唯一的存储文件名 ==========
        String storedName = UUID.randomUUID().toString() + fileService.getFileExtension(fileName);

        // ========== 5. 扁平化保存到物理目录（所有文件都在同一层级）==========
        Path filePath = physicalDir.resolve(storedName);
        Files.write(filePath, fileContent);
        log.debug("  💾 物理文件已保存: {}", filePath);

        // ========== 6. 构建相对路径（格式: ./uploads/user_X_xxx/uuid.ext）==========
        // 从绝对路径中提取相对路径部分
        String absolutePath = filePath.toString();
        String relativePath;

        // 查找 "uploads" 目录的位置
        int uploadsIndex = absolutePath.indexOf("uploads");
        if (uploadsIndex != -1) {
            // 截取从 uploads 开始的路径，并转换为反斜杠格式
            relativePath = ".\\" + absolutePath.substring(uploadsIndex).replace("/", "\\");
        } else {
            // 兜底方案：如果找不到 uploads，使用文件名构建路径
            String userDir = physicalDir.getFileName().toString(); // 例如: user_6_bbb
            relativePath = ".\\uploads\\" + userDir + "\\" + storedName;
        }

        log.debug("  📍 相对路径: {}", relativePath);

        // ========== 7. 检测文件类型 ==========
        String contentType = getContentType(fileName);

        // ========== 8. 保存文件信息到数据库（关联到逻辑文件夹）==========
        FileInfo fileInfo = new FileInfo();
        fileInfo.setFileName(fileName);              // 原始文件名
        fileInfo.setStoredName(storedName);          // 物理存储名称（UUID）
        fileInfo.setFileType(contentType);           // MIME 类型
        fileInfo.setFileSize(fileSize);              // 文件大小
        fileInfo.setFilePath(relativePath);          // 相对路径（./uploads/user_X_xxx/uuid.ext）
        fileInfo.setMd5(md5);                        // MD5 校验
        fileInfo.setOwner(owner);                    // 所有者
        fileInfo.setFolder(folder);                  // 逻辑父文件夹（数据库关联）
        fileInfo.setIsDeleted(false);

        fileInfoRepository.save(fileInfo);

        // ========== 9. 更新用户存储空间 ==========
        owner.setStorageUsed(currentUsed + fileSize);
        userRepository.save(owner);

        log.info("  ✅ 文件已保存: {} (路径: {}, 逻辑文件夹ID: {}, 大小: {})",
                fileName, relativePath, folder.getId(), formatFileSize(fileSize));
    }

    /**
     * 获取文件的父路径
     * 例如: "folder1/folder2/file.txt" -> "folder1/folder2"
     */
    private String getParentPath(String entryName) {
        if (entryName == null || entryName.isEmpty()) {
            return null;
        }

        int lastSlash = entryName.lastIndexOf('/');
        if (lastSlash > 0) {
            return entryName.substring(0, lastSlash);
        }
        return null;
    }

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

    /**
     * 检查文件是否支持在线预览
     */
    public boolean isSupportPreview(String fileName) {
        String fileType = getFileType(fileName);
        return Arrays.asList("image", "video", "audio", "pdf", "word", "text")
                .contains(fileType);
    }
}