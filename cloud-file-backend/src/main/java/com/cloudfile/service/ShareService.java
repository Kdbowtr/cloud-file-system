package com.cloudfile.service;

import com.cloudfile.dto.BatchShareContentDTO;
import com.cloudfile.dto.ShareInfoDTO;
import com.cloudfile.dto.SharedFolderContentDTO;
import com.cloudfile.dto.request.BatchShareRequest;
import com.cloudfile.dto.response.BatchShareResponse;
import com.cloudfile.entity.*;
import com.cloudfile.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ShareService {

    private static final Logger log = LoggerFactory.getLogger(ShareService.class);

    @Autowired
    private ShareRepository shareRepository;

    @Autowired
    private BatchShareItemRepository batchShareItemRepository;

    @Autowired
    private FileInfoRepository fileRepository;

    @Autowired
    private FolderRepository folderRepository;

    @Autowired
    private ShareAccessLogRepository accessLogRepository;

    @Autowired
    private UserRepository userRepository;

    @Value("${app.base-url:http://localhost:8081}")
    private String baseUrl;

    // ==================== 创建分享 ====================
    /**
     * 批量分享文件和文件夹
     */
    @Transactional
    public BatchShareResponse batchShare(BatchShareRequest request, Long userId) {
        // 验证请求
        validateBatchShareRequest(request, userId);

        BatchShareResponse response = new BatchShareResponse();
        response.setMode(request.getMode());

        if (request.getMode() == BatchShareRequest.ShareMode.SINGLE) {
            // 单个分享模式：创建虚拟文件夹
            response.setSingleShare(createSingleBatchShare(request, userId));
        } else {
            // 多个分享模式：为每个项目创建独立分享
            response.setMultipleShares(createMultipleBatchShares(request, userId));
        }

        return response;
    }

    /**
     * 验证批量分享请求
     */
    private void validateBatchShareRequest(BatchShareRequest request, Long userId) {
        if ((request.getFileIds() == null || request.getFileIds().isEmpty()) &&
                (request.getFolderIds() == null || request.getFolderIds().isEmpty())) {
            throw new RuntimeException("请至少选择一个文件或文件夹");
        }

        // 验证文件权限
        if (request.getFileIds() != null) {
            for (Long fileId : request.getFileIds()) {
                FileInfo file = fileRepository.findById(fileId)
                        .orElseThrow(() -> new RuntimeException("文件不存在: " + fileId));

                if (!file.getOwner().getId().equals(userId)) {
                    throw new RuntimeException("无权分享文件: " + file.getFileName());
                }

                if (file.getIsDeleted()) {
                    throw new RuntimeException("已删除的文件无法分享: " + file.getFileName());
                }
            }
        }

        // 验证文件夹权限
        if (request.getFolderIds() != null) {
            for (Long folderId : request.getFolderIds()) {
                Folder folder = folderRepository.findById(folderId)
                        .orElseThrow(() -> new RuntimeException("文件夹不存在: " + folderId));

                if (!folder.getOwner().getId().equals(userId)) {
                    throw new RuntimeException("无权分享文件夹: " + folder.getFolderName());
                }

                if (folder.getIsDeleted()) {
                    throw new RuntimeException("已删除的文件夹无法分享: " + folder.getFolderName());
                }
            }
        }
    }

    /**
     * 创建单个批量分享（虚拟文件夹）
     */
    private BatchShareResponse.SingleShareResult createSingleBatchShare(
            BatchShareRequest request, Long userId) {

        // 创建虚拟分享（不创建实际文件夹）
        String shareCode = generateShareCode();
        LocalDateTime expireTime = request.getExpireDays() != null && request.getExpireDays() > 0
                ? LocalDateTime.now().plusDays(request.getExpireDays())
                : null;

        // 统计信息
        int totalFiles = 0;
        int totalFolders = 0;
        long totalSize = 0;

        // 统计选中的文件
        if (request.getFileIds() != null) {
            List<FileInfo> files = fileRepository.findAllById(request.getFileIds());
            totalFiles += files.size();
            totalSize += files.stream()
                    .mapToLong(f -> f.getFileSize() != null ? f.getFileSize() : 0)
                    .sum();
        }

        // 统计选中的文件夹
        if (request.getFolderIds() != null) {
            for (Long folderId : request.getFolderIds()) {
                FolderStats stats = calculateFolderStats(folderId);
                totalFiles += stats.fileCount;
                totalFolders += stats.folderCount + 1; // +1 for the folder itself
                totalSize += stats.totalSize;
            }
        }

        // 创建分享记录
        Share share = new Share();
        share.setShareCode(shareCode);
        share.setShareType("batch"); // ⭐ 新增类型
        share.setResourceId(null); // 批量分享没有单一资源ID
        share.setUserId(userId);
        share.setShareName("批量分享"); // 或者生成更好的名称
        share.setShareSize(totalSize);
        share.setFileCount(totalFiles);
        share.setFolderCount(totalFolders);
        share.setExpireTime(expireTime);
        share.setAccessPassword(request.getPassword());
        share.setAllowSave(request.getAllowSave() != null ? request.getAllowSave() : true);
        share.setAllowDownload(request.getAllowDownload() != null ? request.getAllowDownload() : true);

        share = shareRepository.save(share);

        // 创建批量分享项目关联表（需要新表）
        saveBatchShareItems(share.getId(), request.getFileIds(), request.getFolderIds());

        // 构建返回结果
        BatchShareResponse.SingleShareResult result = new BatchShareResponse.SingleShareResult();
        result.setShareCode(shareCode);
        result.setShareUrl(String.format("%s/share/%s", baseUrl, shareCode));
        result.setShareName("批量分享");
        result.setTotalFiles(totalFiles);
        result.setTotalFolders(totalFolders);
        result.setTotalSize(totalSize);

        return result;
    }

    /**
     * 创建多个独立分享
     */
    private List<BatchShareResponse.MultipleShareResult> createMultipleBatchShares(
            BatchShareRequest request, Long userId) {

        List<BatchShareResponse.MultipleShareResult> results = new ArrayList<>();

        // 为每个文件创建分享
        if (request.getFileIds() != null) {
            for (Long fileId : request.getFileIds()) {
                FileInfo file = fileRepository.findById(fileId).orElse(null);
                if (file == null) continue;

                try {
                    ShareInfoDTO share = createFileShare(
                            fileId,
                            userId,
                            request.getExpireDays(),
                            request.getPassword(),
                            request.getAllowSave(),
                            request.getAllowDownload()
                    );

                    BatchShareResponse.MultipleShareResult result =
                            new BatchShareResponse.MultipleShareResult();
                    result.setItemName(file.getFileName());
                    result.setItemType("file");
                    result.setShareCode(share.getShareCode());
                    result.setShareUrl(String.format("%s/share/%s", baseUrl, share.getShareCode()));
                    results.add(result);
                } catch (Exception e) {
                    // 记录错误但继续处理其他项
                    log.error("Failed to share file: " + file.getFileName(), e);
                }
            }
        }

        // 为每个文件夹创建分享
        if (request.getFolderIds() != null) {
            for (Long folderId : request.getFolderIds()) {
                Folder folder = folderRepository.findById(folderId).orElse(null);
                if (folder == null) continue;

                try {
                    ShareInfoDTO share = createFolderShare(
                            folderId,
                            userId,
                            request.getExpireDays(),
                            request.getPassword(),
                            request.getAllowSave(),
                            request.getAllowDownload()
                    );

                    BatchShareResponse.MultipleShareResult result =
                            new BatchShareResponse.MultipleShareResult();
                    result.setItemName(folder.getFolderName());
                    result.setItemType("folder");
                    result.setShareCode(share.getShareCode());
                    result.setShareUrl(String.format("%s/share/%s", baseUrl, share.getShareCode()));
                    results.add(result);
                } catch (Exception e) {
                    log.error("Failed to share folder: " + folder.getFolderName(), e);
                }
            }
        }

        return results;
    }

    /**
     * 保存批量分享项目关联
     */
    private void saveBatchShareItems(Long shareId, List<Long> fileIds, List<Long> folderIds) {
        if (fileIds != null) {
            for (Long fileId : fileIds) {
                BatchShareItem item = new BatchShareItem();
                item.setShareId(shareId);
                item.setItemType("file");
                item.setItemId(fileId);
                batchShareItemRepository.save(item);
            }
        }

        if (folderIds != null) {
            for (Long folderId : folderIds) {
                BatchShareItem item = new BatchShareItem();
                item.setShareId(shareId);
                item.setItemType("folder");
                item.setItemId(folderId);
                batchShareItemRepository.save(item);
            }
        }
    }

    /**
     * 获取批量分享的内容
     */
    public BatchShareContentDTO getBatchShareContent(String shareCode, String password) {
        Share share = validateShare(shareCode, password);

        if (!"batch".equals(share.getShareType())) {
            throw new RuntimeException("此分享不是批量分享");
        }

        // 获取批量分享包含的项目
        List<BatchShareItem> items = batchShareItemRepository.findByShareId(share.getId());

        List<BatchShareContentDTO.Item> files = new ArrayList<>();
        List<BatchShareContentDTO.Item> folders = new ArrayList<>();

        for (BatchShareItem item : items) {
            if ("file".equals(item.getItemType())) {
                FileInfo file = fileRepository.findById(item.getItemId()).orElse(null);
                if (file != null && !file.getIsDeleted()) {
                    BatchShareContentDTO.Item fileItem = new BatchShareContentDTO.Item();
                    fileItem.setId(file.getId());
                    fileItem.setName(file.getFileName());
                    fileItem.setType("file");
                    fileItem.setSize(file.getFileSize());
                    fileItem.setFileType(file.getFileType());
                    fileItem.setCanPreview(isPreviewable(file.getFileType()));
                    files.add(fileItem);
                }
            } else if ("folder".equals(item.getItemType())) {
                Folder folder = folderRepository.findById(item.getItemId()).orElse(null);
                if (folder != null && !folder.getIsDeleted()) {
                    BatchShareContentDTO.Item folderItem = new BatchShareContentDTO.Item();
                    folderItem.setId(folder.getId());
                    folderItem.setName(folder.getFolderName());
                    folderItem.setType("folder");

                    // 统计文件夹信息
                    FolderStats stats = calculateFolderStats(folder.getId());
                    folderItem.setSize(stats.totalSize);
                    folderItem.setFileCount(stats.fileCount);
                    folderItem.setFolderCount(stats.folderCount);

                    folders.add(folderItem);
                }
            }
        }

        BatchShareContentDTO content = new BatchShareContentDTO();
        content.setFiles(files);
        content.setFolders(folders);

        return content;
    }
    /**
     * 创建文件分享
     */
    @Transactional
    public ShareInfoDTO createFileShare(Long fileId, Long userId, Integer expireDays,
                                        String password, Boolean allowSave, Boolean allowDownload) {
        // 验证文件
        FileInfo file = fileRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("文件不存在"));

        if (!file.getOwner().getId().equals(userId)) {
            throw new RuntimeException("无权分享此文件");
        }
        if (file.getIsDeleted()) {
            throw new RuntimeException("已删除的文件无法分享");
        }

        // ⭐ 计算过期时间
        LocalDateTime expireTime = expireDays != null && expireDays > 0
                ? LocalDateTime.now().plusDays(expireDays)
                : null;

        // ⭐ 查找该用户是否已分享过此文件（未取消的记录）
        Optional<Share> existing = shareRepository
                .findByUserIdAndResourceIdAndShareTypeAndIsCancelledFalse(userId, fileId, "file");

        Share share;
        if (existing.isPresent()) {
            // ⭐ 已有分享记录 → 更新配置，重新激活
            share = existing.get();
            share.setExpireTime(expireTime);
            share.setAccessPassword(password);
            share.setAllowSave(allowSave != null ? allowSave : true);
            share.setAllowDownload(allowDownload != null ? allowDownload : true);
            share.setIsCancelled(false);
            // shareName 跟着文件名走（防止文件被重命名后不同步）
            share.setShareName(file.getFileName());
            share.setShareSize(file.getFileSize());
        } else {
            // ⭐ 没有分享记录 → 新建
            share = new Share();
            share.setShareCode(generateShareCode());
            share.setShareType("file");
            share.setResourceId(fileId);
            share.setUserId(userId);
            share.setShareName(file.getFileName());
            share.setShareSize(file.getFileSize());
            share.setFileCount(1);
            share.setFolderCount(0);
            share.setExpireTime(expireTime);
            share.setAccessPassword(password);
            share.setAllowSave(allowSave != null ? allowSave : true);
            share.setAllowDownload(allowDownload != null ? allowDownload : true);
        }

        share = shareRepository.save(share);
        return convertToDTO(share);
    }

    /**
     * 创建文件夹分享
     */
    @Transactional
    public ShareInfoDTO createFolderShare(Long folderId, Long userId, Integer expireDays,
                                          String password, Boolean allowSave, Boolean allowDownload) {
        // 验证文件夹
        Folder folder = folderRepository.findById(folderId)
                .orElseThrow(() -> new RuntimeException("文件夹不存在"));

        if (!folder.getOwner().getId().equals(userId)) {
            throw new RuntimeException("无权分享此文件夹");
        }
        if (folder.getIsDeleted()) {
            throw new RuntimeException("已删除的文件夹无法分享");
        }

        // ⭐ 统计文件夹信息（每次都重新统计，保持数据最新）
        FolderStats stats = calculateFolderStats(folderId);

        // ⭐ 计算过期时间
        LocalDateTime expireTime = expireDays != null && expireDays > 0
                ? LocalDateTime.now().plusDays(expireDays)
                : null;

        // ⭐ 查找该用户是否已分享过此文件夹（未取消的记录）
        Optional<Share> existing = shareRepository
                .findByUserIdAndResourceIdAndShareTypeAndIsCancelledFalse(userId, folderId, "folder");

        Share share;
        if (existing.isPresent()) {
            // ⭐ 已有分享记录 → 更新配置
            share = existing.get();
            share.setExpireTime(expireTime);
            share.setAccessPassword(password);
            share.setAllowSave(allowSave != null ? allowSave : true);
            share.setAllowDownload(allowDownload != null ? allowDownload : true);
            share.setIsCancelled(false);
            // 文件夹名和统计数据同步更新
            share.setShareName(folder.getFolderName());
            share.setShareSize(stats.totalSize);
            share.setFileCount(stats.fileCount);
            share.setFolderCount(stats.folderCount);
        } else {
            // ⭐ 没有分享记录 → 新建
            share = new Share();
            share.setShareCode(generateShareCode());
            share.setShareType("folder");
            share.setResourceId(folderId);
            share.setUserId(userId);
            share.setShareName(folder.getFolderName());
            share.setShareSize(stats.totalSize);
            share.setFileCount(stats.fileCount);
            share.setFolderCount(stats.folderCount);
            share.setExpireTime(expireTime);
            share.setAccessPassword(password);
            share.setAllowSave(allowSave != null ? allowSave : true);
            share.setAllowDownload(allowDownload != null ? allowDownload : true);
        }

        share = shareRepository.save(share);
        return convertToDTO(share);
    }

    // ==================== 访问分享 ====================

    /**
     * 获取分享信息
     */
    public ShareInfoDTO getShareInfo(String shareCode, String password, String visitorIp) {
        Share share = shareRepository.findByShareCode(shareCode)
                .orElseThrow(() -> new RuntimeException("分享不存在"));

        // 检查是否已取消
        if (share.getIsCancelled()) {
            throw new RuntimeException("分享已取消");
        }

        // 检查是否过期
        if (share.getExpireTime() != null && LocalDateTime.now().isAfter(share.getExpireTime())) {
            throw new RuntimeException("分享已过期");
        }

        // 增加浏览次数
        share.setViewCount((share.getViewCount() == null ? 0 : share.getViewCount()) + 1);
        shareRepository.save(share);

        // 记录访问日志
        logAccess(share.getId(), null, visitorIp, "view");

        // 构建返回信息
        ShareInfoDTO info = new ShareInfoDTO();
        info.setShareCode(share.getShareCode());
        info.setShareType(share.getShareType());
        info.setShareName(share.getShareName());
        info.setId(share.getId());
        info.setDownloadCount(share.getDownloadCount());
        info.setExpireTime(share.getExpireTime());
        info.setViewCount(share.getViewCount());

        // 获取分享者昵称
        User owner = userRepository.findById(share.getUserId()).orElse(null);
        info.setOwnerName(owner != null ? owner.getUsername() : "未知用户");

        info.setShareSize(share.getShareSize());
        info.setFileCount(share.getFileCount());
        info.setFolderCount(share.getFolderCount());
        info.setExpireTime(share.getExpireTime());
        info.setIsExpired(share.getExpireTime() != null && LocalDateTime.now().isAfter(share.getExpireTime()));
        info.setHasPassword(share.getAccessPassword() != null && !share.getAccessPassword().isEmpty());

        // 验证密码
        boolean passwordCorrect = true;
        if (info.getHasPassword()) {
            passwordCorrect = password != null && password.equals(share.getAccessPassword());
        }
        info.setPasswordCorrect(passwordCorrect);
        info.setResourceId(share.getResourceId());
        info.setSaveCount(share.getSaveCount());
        info.setAllowSave(share.getAllowSave());
        info.setAllowDownload(share.getAllowDownload());
        info.setCreatedAt(share.getCreatedAt());

        return info;
    }



    /**
     * 获取分享的文件夹内容
     */
    public SharedFolderContentDTO getSharedFolderContent(String shareCode, Long folderId,
                                                         String password, String visitorIp) {
        // 验证分享

        Share share = validateShare(shareCode, password);

//        if (!"folder".equals(share.getShareType())) {
//            throw new RuntimeException("此分享不是文件夹");
//        }

        // 确定要访问的文件夹ID（null表示根文件夹）
        Long targetFolderId = folderId != null ? folderId : share.getResourceId();

        // 验证文件夹是否在分享范围内
        if (!isInShareScope(targetFolderId, share.getResourceId()) && share.getResourceId() !=null) {
            throw new RuntimeException("无权访问此文件夹");
        }

        // 获取文件夹内容
        List<Folder> folders = folderRepository.findByParentIdAndIsDeleted(targetFolderId, false);
        List<FileInfo> files = fileRepository.findByFolderIdAndIsDeleted(targetFolderId, false);

        // 构建面包屑
        List<SharedFolderContentDTO.FolderBreadcrumb> breadcrumbs =
                buildBreadcrumbs(targetFolderId, share.getResourceId());

        // 构建返回数据
        SharedFolderContentDTO content = new SharedFolderContentDTO();
        content.setBreadcrumbs(breadcrumbs);
        content.setFolders(folders.stream()
                .map(this::convertToSharedFolderItem)
                .collect(Collectors.toList()));
        content.setFiles(files.stream()
                .map(this::convertToSharedFileItem)
                .collect(Collectors.toList()));
        System.out.println("shareCode: "+shareCode);
        System.out.println("folderId: "+folderId);
        return content;
    }

    // ==================== 下载 ====================

    /**
     * 验证并记录文件下载
     */
    public void validateAndLogDownload(String shareCode, Long fileId, String password,
                                       String visitorIp, Long visitorUserId) {
        Share share = validateShare(shareCode, password);

        if (!share.getAllowDownload()) {
            throw new RuntimeException("分享者不允许下载");
        }

        // 验证文件是否在分享范围内
        if ("file".equals(share.getShareType())) {
            if (!share.getResourceId().equals(fileId)) {
                throw new RuntimeException("无权下载此文件");
            }
        } else {
            // 文件夹分享，验证文件是否在此文件夹下
            FileInfo file = fileRepository.findById(fileId)
                    .orElseThrow(() -> new RuntimeException("文件不存在"));

            if (!isFileInFolder(fileId, share.getResourceId())) {
                throw new RuntimeException("无权下载此文件");
            }
        }

        // 增加下载次数
        share.setDownloadCount((share.getDownloadCount() == null ? 0 : share.getDownloadCount()) + 1);
        shareRepository.save(share);

        // 记录下载日志
        logAccess(share.getId(), visitorUserId, visitorIp, "download");
    }

    // ==================== 转存 ====================

    /**
     * 转存文件到自己的网盘
     */
    @Transactional
    public void saveFileToMyDrive(String shareCode, Long fileId, Long userId,
                                  Long targetFolderId, String password, String visitorIp) {
        Share share = validateShare(shareCode, password);

        if (!share.getAllowSave()) {
            throw new RuntimeException("分享者不允许转存");
        }

        // 获取源文件
        FileInfo sourceFile = fileRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("文件不存在"));

        // 验证文件是否在分享范围内
        if ("file".equals(share.getShareType())) {
            if (!share.getResourceId().equals(fileId)) {
                throw new RuntimeException("无权转存此文件");
            }
        } else {
            if (!isFileInFolder(fileId, share.getResourceId())) {
                throw new RuntimeException("无权转存此文件");
            }
        }

        // 验证目标文件夹
        if (targetFolderId != null) {
            Folder targetFolder = folderRepository.findById(targetFolderId)
                    .orElseThrow(() -> new RuntimeException("目标文件夹不存在"));

            if (!targetFolder.getOwner().getId().equals(userId)) {
                throw new RuntimeException("无权访问目标文件夹");
            }
        }

        // 检查是否已存在同名文件
        String newFileName = sourceFile.getFileName();
        while (fileNameExists(userId, targetFolderId, newFileName)) {
            newFileName = generateNewFileName(newFileName);
        }

        // 创建新文件记录（复制引用，不复制实际文件）
        FileInfo newFile = new FileInfo();
        newFile.setFileName(newFileName);
        newFile.setStoredName(sourceFile.getStoredName()); // 共享存储文件
        newFile.setFileType(sourceFile.getFileType());
        newFile.setFileSize(sourceFile.getFileSize());
        newFile.setFilePath(sourceFile.getFilePath());
        newFile.setMd5(sourceFile.getMd5());
        newFile.setOwner(userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("用户不存在")));
        newFile.setFolder(targetFolderId != null
                ? folderRepository.findById(targetFolderId).orElse(null)
                : null);
        newFile.setIsShared(false);
        newFile.setIsDeleted(false);

        fileRepository.save(newFile);

        // 增加转存次数
        share.setSaveCount((share.getSaveCount() == null ? 0 : share.getSaveCount()) + 1);
        shareRepository.save(share);

        // 记录转存日志
        logAccess(share.getId(), userId, visitorIp, "save");
    }

    /**
     * 转存文件夹到自己的网盘
     */
    @Transactional
    public void saveFolderToMyDrive(String shareCode, Long sourceFolderId, Long userId,
                                    Long targetFolderId, String password, String visitorIp) {
        Share share = validateShare(shareCode, password);

        if (!share.getAllowSave()) {
            throw new RuntimeException("分享者不允许转存");
        }

        if (!"folder".equals(share.getShareType())) {
            throw new RuntimeException("此分享不是文件夹");
        }

        // 确定源文件夹（null表示转存整个分享的根文件夹）
        Long actualSourceId = sourceFolderId != null ? sourceFolderId : share.getResourceId();

        // 验证源文件夹是否在分享范围内
        if (!isInShareScope(actualSourceId, share.getResourceId())) {
            throw new RuntimeException("无权转存此文件夹");
        }

        // 验证目标文件夹
        if (targetFolderId != null) {
            Folder targetFolder = folderRepository.findById(targetFolderId)
                    .orElseThrow(() -> new RuntimeException("目标文件夹不存在"));

            if (!targetFolder.getOwner().getId().equals(userId)) {
                throw new RuntimeException("无权访问目标文件夹");
            }
        }

        // 递归复制文件夹
        copyFolderRecursively(actualSourceId, targetFolderId, userId);

        // 增加转存次数
        share.setSaveCount((share.getSaveCount() == null ? 0 : share.getSaveCount()) + 1);
        shareRepository.save(share);

        // 记录转存日志
        logAccess(share.getId(), userId, visitorIp, "save");
    }

    // ==================== 管理分享 ====================

    /**
     * 获取用户的所有分享
     */
    public List<ShareInfoDTO> getUserShares(Long userId) {
        List<Share> shares = shareRepository.findByUserIdAndIsCancelledFalseOrderByCreatedAtDesc(userId);
        return shares.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    /**
     * 取消分享
     */
    @Transactional
    public void cancelShare(Long shareId, Long userId) {
        Share share = shareRepository.findById(shareId)
                .orElseThrow(() -> new RuntimeException("分享不存在"));

        if (!share.getUserId().equals(userId)) {
            throw new RuntimeException("无权取消此分享");
        }

        share.setIsCancelled(true);
        shareRepository.save(share);
    }

    // ==================== 工具方法 ====================

    /**
     * 生成分享码（8位随机字符串）
     */
    private String generateShareCode() {
        String chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        Random random = new Random();
        StringBuilder code = new StringBuilder();

        for (int i = 0; i < 8; i++) {
            code.append(chars.charAt(random.nextInt(chars.length())));
        }

        // 检查是否重复
        if (shareRepository.existsByShareCode(code.toString())) {
            return generateShareCode(); // 递归重新生成
        }

        return code.toString();
    }

    /**
     * 计算文件夹统计信息
     */
    private FolderStats calculateFolderStats(Long folderId) {
        FolderStats stats = new FolderStats();
        calculateFolderStatsRecursive(folderId, stats);
        return stats;
    }

    private void calculateFolderStatsRecursive(Long folderId, FolderStats stats) {
        // 统计子文件夹
        List<Folder> subFolders = folderRepository.findByParentIdAndIsDeleted(folderId, false);
        stats.folderCount += subFolders.size();

        // 递归统计
        for (Folder subFolder : subFolders) {
            calculateFolderStatsRecursive(subFolder.getId(), stats);
        }

        // 统计文件
        List<FileInfo> files = fileRepository.findByFolderIdAndIsDeleted(folderId, false);
        stats.fileCount += files.size();
        stats.totalSize += files.stream()
                .mapToLong(f -> f.getFileSize() != null ? f.getFileSize() : 0)
                .sum();
    }

    /**
     * 验证分享有效性
     */
    private Share validateShare(String shareCode, String password) {
        Share share = shareRepository.findByShareCode(shareCode)
                .orElseThrow(() -> new RuntimeException("分享不存在"));

        if (share.getIsCancelled()) {
            throw new RuntimeException("分享已取消");
        }

        if (share.getExpireTime() != null && LocalDateTime.now().isAfter(share.getExpireTime())) {
            throw new RuntimeException("分享已过期");
        }

        if (share.getAccessPassword() != null && !share.getAccessPassword().isEmpty()) {
            if (password == null || !password.equals(share.getAccessPassword())) {
                throw new RuntimeException("访问密码错误");
            }
        }

        return share;
    }

    /**
     * 检查文件夹是否在分享范围内
     */
    private boolean isInShareScope(Long folderId, Long rootFolderId) {
        if (folderId.equals(rootFolderId)) {
            return true;
        }

        Folder folder = folderRepository.findById(folderId).orElse(null);
        if (folder == null) {
            return false;
        }

        Folder parent = folder.getParent();
        while (parent != null) {
            if (parent.getId().equals(rootFolderId)) {
                return true;
            }
            parent = parent.getParent();
        }

        return false;
    }

    /**
     * 检查文件是否在文件夹下
     */
    private boolean isFileInFolder(Long fileId, Long folderId) {
        FileInfo file = fileRepository.findById(fileId).orElse(null);
        if (file == null) {
            return false;
        }

        Folder fileFolder = file.getFolder();
        if (fileFolder == null && folderId == null) {
            return true;
        }

        if (fileFolder != null && fileFolder.getId().equals(folderId)) {
            return true;
        }

        // 递归检查父文件夹
        if (fileFolder != null) {
            return isInShareScope(fileFolder.getId(), folderId);
        }

        return false;
    }
// ==================== 新增：获取 batch 分享内某个文件夹的内容 ====================
// 追加到 ShareService.java 中

    /**
     * 获取 batch 分享内某个子文件夹的内容
     * 与 getSharedFolderContent 的区别：
     *   - share.resourceId 为 null，不做 isInShareScope 校验（改为验证文件夹归属于分享项目）
     *   - 只验证 folderId 确实属于该 batch 分享的某个顶层文件夹的子树
     */
    public SharedFolderContentDTO getBatchFolderContent(String shareCode, Long folderId,
                                                        String password) {
        Share share = validateShare(shareCode, password);

        if (!"batch".equals(share.getShareType())) {
            throw new RuntimeException("此分享不是批量分享");
        }

        if (folderId == null) {
            throw new RuntimeException("folderId 不能为空");
        }

        // 验证该 folderId 属于此 batch 分享的某个顶层文件夹的子树
        if (!isFolderInBatchShare(share.getId(), folderId)) {
            throw new RuntimeException("无权访问此文件夹");
        }

        // 获取文件夹内容
        List<Folder> folders = folderRepository.findByParentIdAndIsDeleted(folderId, false);
        List<FileInfo> files = fileRepository.findByFolderIdAndIsDeleted(folderId, false);

        // 构建面包屑（以该 folderId 本身为当前节点，不需要 rootFolderId 约束）
        List<SharedFolderContentDTO.FolderBreadcrumb> breadcrumbs =
                buildBatchBreadcrumbs(folderId, share.getId());

        SharedFolderContentDTO content = new SharedFolderContentDTO();
        content.setBreadcrumbs(breadcrumbs);
        content.setFolders(folders.stream()
                .map(this::convertToSharedFolderItem)
                .collect(Collectors.toList()));
        content.setFiles(files.stream()
                .map(this::convertToSharedFileItem)
                .collect(Collectors.toList()));

        return content;
    }

    /**
     * 检查 folderId 是否属于某个 batch 分享顶层文件夹的子树
     */
    private boolean isFolderInBatchShare(Long shareId, Long folderId) {
        // 获取该 batch 分享的所有顶层文件夹
        List<BatchShareItem> items = batchShareItemRepository.findByShareId(shareId);
        List<Long> rootFolderIds = items.stream()
                .filter(i -> "folder".equals(i.getItemType()))
                .map(BatchShareItem::getItemId)
                .collect(Collectors.toList());

        // 检查 folderId 是否等于某个顶层文件夹，或是其子孙文件夹
        for (Long rootId : rootFolderIds) {
            if (folderId.equals(rootId) || isInShareScope(folderId, rootId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 构建 batch 分享内的面包屑
     * 向上遍历父文件夹，直到遇到 batch 分享的某个顶层文件夹为止
     */
    private List<SharedFolderContentDTO.FolderBreadcrumb> buildBatchBreadcrumbs(
            Long currentFolderId, Long shareId) {

        List<BatchShareItem> items = batchShareItemRepository.findByShareId(shareId);
        Set<Long> rootFolderIds = items.stream()
                .filter(i -> "folder".equals(i.getItemType()))
                .map(BatchShareItem::getItemId)
                .collect(Collectors.toSet());

        List<SharedFolderContentDTO.FolderBreadcrumb> breadcrumbs = new ArrayList<>();

        Long folderId = currentFolderId;
        while (folderId != null) {
            Folder folder = folderRepository.findById(folderId).orElse(null);
            if (folder == null) break;

            SharedFolderContentDTO.FolderBreadcrumb crumb = new SharedFolderContentDTO.FolderBreadcrumb();
            crumb.setFolderId(folder.getId());
            crumb.setFolderName(folder.getFolderName());
            breadcrumbs.add(0, crumb); // 插到最前面

            // 到达顶层文件夹时停止
            if (rootFolderIds.contains(folderId)) break;

            Folder parent = folder.getParent();
            folderId = parent != null ? parent.getId() : null;
        }

        return breadcrumbs;
    }
    /**
     * 构建面包屑导航
     */
    private List<SharedFolderContentDTO.FolderBreadcrumb> buildBreadcrumbs(Long currentFolderId, Long rootFolderId) {
        List<SharedFolderContentDTO.FolderBreadcrumb> breadcrumbs = new ArrayList<>();

        // 添加根文件夹
        Folder rootFolder = folderRepository.findById(rootFolderId).orElse(null);
        if (rootFolder != null) {
            SharedFolderContentDTO.FolderBreadcrumb root = new SharedFolderContentDTO.FolderBreadcrumb();
            root.setFolderId(rootFolder.getId());
            root.setFolderName(rootFolder.getFolderName());
            breadcrumbs.add(root);
        }

        // 如果当前文件夹就是根文件夹，直接返回
        if (currentFolderId.equals(rootFolderId)) {
            return breadcrumbs;
        }

        // 构建路径
        List<Folder> path = new ArrayList<>();
        Long folderId = currentFolderId;

        while (folderId != null && !folderId.equals(rootFolderId)) {
            Folder folder = folderRepository.findById(folderId).orElse(null);
            if (folder == null) {
                break;
            }
            path.add(0, folder);
            Folder parent = folder.getParent();
            folderId = parent != null ? parent.getId() : null;
        }

        // 转换为面包屑
        for (Folder folder : path) {
            SharedFolderContentDTO.FolderBreadcrumb crumb = new SharedFolderContentDTO.FolderBreadcrumb();
            crumb.setFolderId(folder.getId());
            crumb.setFolderName(folder.getFolderName());
            breadcrumbs.add(crumb);
        }

        return breadcrumbs;
    }

    /**
     * 递归复制文件夹
     */
    private void copyFolderRecursively(Long sourceFolderId, Long targetParentId, Long userId) {
        // 获取源文件夹
        Folder sourceFolder = folderRepository.findById(sourceFolderId)
                .orElseThrow(() -> new RuntimeException("源文件夹不存在"));

        // 创建新文件夹
        String newFolderName = sourceFolder.getFolderName();
        while (folderNameExists(userId, targetParentId, newFolderName)) {
            newFolderName = generateNewFolderName(newFolderName);
        }

        Folder newFolder = new Folder();
        newFolder.setFolderName(newFolderName);
        newFolder.setOwner(userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("用户不存在")));
        newFolder.setParent(targetParentId != null
                ? folderRepository.findById(targetParentId).orElse(null)
                : null);
        newFolder.setIsDeleted(false);
        newFolder = folderRepository.save(newFolder);

        // 复制文件
        List<FileInfo> files = fileRepository.findByFolderIdAndIsDeleted(sourceFolderId, false);
        for (FileInfo file : files) {
            FileInfo newFile = new FileInfo();
            newFile.setFileName(file.getFileName());
            newFile.setStoredName(file.getStoredName());
            newFile.setFileType(file.getFileType());
            newFile.setFileSize(file.getFileSize());
            newFile.setFilePath(file.getFilePath());
            newFile.setMd5(file.getMd5());
            newFile.setOwner(userRepository.findById(userId)
                    .orElseThrow(() -> new RuntimeException("用户不存在")));
            newFile.setFolder(newFolder);
            newFile.setIsShared(false);
            newFile.setIsDeleted(false);
            fileRepository.save(newFile);
        }

        // 递归复制子文件夹
        List<Folder> subFolders = folderRepository.findByParentIdAndIsDeleted(sourceFolderId, false);
        for (Folder subFolder : subFolders) {
            copyFolderRecursively(subFolder.getId(), newFolder.getId(), userId);
        }
    }

    /**
     * 生成新文件名（避免重名）
     */
    private String generateNewFileName(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex > 0) {
            String name = fileName.substring(0, dotIndex);
            String ext = fileName.substring(dotIndex);
            return name + "_副本" + ext;
        }
        return fileName + "_副本";
    }

    /**
     * 生成新文件夹名（避免重名）
     */
    private String generateNewFolderName(String folderName) {
        return folderName + "_副本";
    }

    /**
     * 记录访问日志
     */
    private void logAccess(Long shareId, Long visitorUserId, String visitorIp, String actionType) {
        ShareAccessLog log = new ShareAccessLog();
        log.setShareId(shareId);
        log.setVisitorUserId(visitorUserId);
        log.setVisitorIp(visitorIp);
        log.setActionType(actionType);
        accessLogRepository.save(log);
    }

    /**
     * 转换为DTO
     */
    private ShareInfoDTO convertToDTO(Share share) {
        ShareInfoDTO dto = new ShareInfoDTO();
        dto.setId(share.getId());
        dto.setShareCode(share.getShareCode());
        dto.setShareType(share.getShareType());
        dto.setResourceId(share.getResourceId());
        dto.setShareName(share.getShareName());
        dto.setShareSize(share.getShareSize());
        dto.setFileCount(share.getFileCount());
        dto.setFolderCount(share.getFolderCount());
        dto.setExpireTime(share.getExpireTime());
        dto.setHasPassword(share.getAccessPassword() != null && !share.getAccessPassword().isEmpty());
        dto.setAllowSave(share.getAllowSave());
        dto.setAllowDownload(share.getAllowDownload());
        dto.setViewCount(share.getViewCount());
        dto.setSaveCount(share.getSaveCount());
        dto.setDownloadCount(share.getDownloadCount());
        dto.setCreatedAt(share.getCreatedAt());
        return dto;
    }

    private SharedFolderContentDTO.SharedFolderItem convertToSharedFolderItem(Folder folder) {
        SharedFolderContentDTO.SharedFolderItem item = new SharedFolderContentDTO.SharedFolderItem();
        item.setId(folder.getId());
        item.setFolderName(folder.getFolderName());
        item.setCreatedAt(folder.getCreatedAt());
        return item;
    }

    private SharedFolderContentDTO.SharedFileItem convertToSharedFileItem(FileInfo file) {
        SharedFolderContentDTO.SharedFileItem item = new SharedFolderContentDTO.SharedFileItem();
        item.setId(file.getId());
        item.setFileName(file.getFileName());
        item.setFileType(file.getFileType());
        item.setFileSize(file.getFileSize());
        item.setCanPreview(isPreviewable(file.getFileType()));
        item.setCreatedAt(file.getCreatedAt());
        return item;
    }

    private boolean fileNameExists(Long userId, Long folderId, String fileName) {
        if (folderId == null) {
            return fileRepository.existsByOwnerIdAndFolderIsNullAndFileNameAndIsDeleted(
                    userId, fileName, false);
        }
        return fileRepository.existsByOwnerIdAndFolderIdAndFileNameAndIsDeleted(
                userId, folderId, fileName, false);
    }

    private boolean folderNameExists(Long userId, Long parentId, String folderName) {
        if (parentId == null) {
            return folderRepository.existsByOwnerIdAndParentIsNullAndFolderNameAndIsDeleted(
                    userId, folderName, false);
        }
        return folderRepository.existsByOwnerIdAndParentIdAndFolderNameAndIsDeleted(
                userId, parentId, folderName, false);
    }

    private boolean isPreviewable(String fileType) {
        if (fileType == null) return false;
        return fileType.startsWith("image/") ||
                fileType.startsWith("video/") ||
                fileType.startsWith("audio/") ||
                fileType.equals("application/pdf") ||
                fileType.startsWith("text/");
    }

    /**
     * 文件夹统计信息
     */
    private static class FolderStats {
        long totalSize = 0;
        int fileCount = 0;
        int folderCount = 0;
    }
}
