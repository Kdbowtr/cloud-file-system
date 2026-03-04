package com.cloudfile.service;

import com.cloudfile.dto.TrashDTO;
import com.cloudfile.entity.FileInfo;
import com.cloudfile.entity.Folder;
import com.cloudfile.entity.User;
import com.cloudfile.repository.FileInfoRepository;
import com.cloudfile.repository.FolderRepository;
import com.cloudfile.repository.UserRepository;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;

import java.io.File;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
@Slf4j
@Service
public class TrashService {
    @Autowired
    FileInfoRepository fileInfoRepository;

    @Autowired
    FolderRepository folderRepository;

    @Autowired
    UserRepository userRepository;


    // 删除文件
    @Transactional
    public void softDeleteFile(Long fileId, User user) {
        FileInfo file = fileInfoRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("文件不存在"));

        if (!file.getOwner().getId().equals(user.getId())) {
            throw new RuntimeException("非法用户");
        }

        // 单独删除的文件，deleteRootFolderId 保持为 null
        file.setIsDeleted(true);
        file.setDeletedAt(LocalDateTime.now());
        file.setDeleteRootFolderId(null);

        fileInfoRepository.save(file);

        // 更新用户存储空间
        long totalSize = file.getFileSize();
        long used = user.getStorageUsed() == null ? 0 : user.getStorageUsed();
        user.setStorageUsed(Math.max(0, used - totalSize));
        userRepository.save(user);
    }


    // 删除文件夹
    @Transactional
    public void softDeleteFolder(Long folderId, User user) {
        Folder folder = folderRepository.findById(folderId)
                .orElseThrow(() -> new RuntimeException("文件夹不存在"));

        if (!folder.getOwner().getId().equals(user.getId())) {
            throw new RuntimeException("无权限");
        }

        // 1️⃣ 统计要释放的空间（整个文件夹树）
        Long totalSize = fileInfoRepository.sumSizeByFolderTree(folderId);
        if (totalSize == null) {
            totalSize = 0L;
        }

        // 2️⃣ 标记根文件夹（deleteRootFolderId 指向自己）
        folder.setIsDeleted(true);
        folder.setDeletedAt(LocalDateTime.now());
        folder.setDeleteRootFolderId(folderId); // 关键：指向自己
        folderRepository.save(folder);

        // 3️⃣ 批量标记子文件夹和文件（deleteRootFolderId 都指向根）
        folderRepository.markDeletedByRootId(folderId);
        fileInfoRepository.markDeletedByRootId(folderId);

        // 4️⃣ 更新用户存储空间
        long used = user.getStorageUsed() == null ? 0 : user.getStorageUsed();
        user.setStorageUsed(Math.max(0, used - totalSize));
        userRepository.save(user);
    }

//    // 递归标记删除
//    private void markFolderDeleted(Folder folder, Long rootId) {
//
//        folder.setIsDeleted(true);
//        folder.setDeletedAt(LocalDateTime.now());
//        folder.setDeleteRootFolderId(rootId);
//        folderRepository.save(folder);
//
//        // 子文件夹
//        List<Folder> children =
//                folderRepository.findByParentId(folder.getId());
//        for (Folder child : children) {
//            markFolderDeleted(child, rootId);
//        }
//
//        // 子文件
//        fileInfoRepository.markDeletedByFolder(folder.getId(), rootId);
//    }


    // 恢复文件夹
    @Transactional
    public void restoreFolder(Long folderId, User user) {
        Folder rootFolder = folderRepository.findById(folderId)
                .orElseThrow(() -> new RuntimeException("文件夹不存在"));

        if (!rootFolder.getOwner().getId().equals(user.getId())) {
            throw new RuntimeException("无权限");
        }

        if (!Boolean.TRUE.equals(rootFolder.getIsDeleted())) {
            throw new RuntimeException("文件夹未被删除");
        }

        // 只能恢复回收站根节点
        if (rootFolder.getDeleteRootFolderId() == null ||
                !rootFolder.getDeleteRootFolderId().equals(folderId)) {
            throw new RuntimeException("只能恢复回收站中的顶层文件夹");
        }

        // 1️⃣ 检查原父目录是否存在
        Folder parent = rootFolder.getParent();
        if (parent != null && Boolean.TRUE.equals(parent.getIsDeleted())) {
            throw new RuntimeException("原父目录已删除，无法恢复到原位置");
        }

        // 2️⃣ 处理重名冲突（只检查未删除的文件夹）
        String newName = resolveFolderNameConflict(
                parent,
                rootFolder.getFolderName(),
                user
        );

        // 3️⃣ 恢复根文件夹
        rootFolder.setFolderName(newName);
        rootFolder.setIsDeleted(false);
        rootFolder.setDeletedAt(null);
        rootFolder.setDeleteRootFolderId(null);
        folderRepository.save(rootFolder);

        Long rootId = rootFolder.getId();

        // 4️⃣ 批量恢复整个子树（不需要改名，子节点保持原名）
        folderRepository.restoreByRootId(rootId);
        fileInfoRepository.restoreFilesByRootId(rootId);

        // 5️⃣ 恢复用户存储空间
        Long totalSize = fileInfoRepository.sumSizeByFolderTree(rootId);
        if (totalSize != null && totalSize > 0) {
            long used = user.getStorageUsed() == null ? 0 : user.getStorageUsed();
            user.setStorageUsed(used + totalSize);
            userRepository.save(user);
        }
    }

    private String resolveFolderNameConflict(Folder parent, String baseName, User user) {
        String finalName = baseName;
        int index = 1;

        // ⚠️ 关键：只查询未删除的文件夹
        while (folderRepository
                .findByParentAndFolderNameAndOwnerAndIsDeletedFalse(parent, finalName, user)
                .isPresent()) {
            finalName = baseName + "(" + index++ + ")";
        }

        return finalName;
    }



    @Transactional
    public void restoreFile(Long fileId, User user) {
        FileInfo file = fileInfoRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("文件不存在"));

        if (!file.getOwner().getId().equals(user.getId())) {
            throw new RuntimeException("无权限");
        }

        if (!Boolean.TRUE.equals(file.getIsDeleted())) {
            throw new RuntimeException("文件未被删除");
        }

        // 属于已删除文件夹 → 禁止单独恢复
        if (file.getDeleteRootFolderId() != null) {
            throw new IllegalStateException("该文件属于已删除文件夹，请先恢复文件夹");
        }

        // 检查原文件夹是否存在
        Folder targetFolder = file.getFolder();

        if (targetFolder != null && Boolean.TRUE.equals(targetFolder.getIsDeleted())) {
            // 原目录已删除，重建目录结构
            targetFolder = ensureFolderPath(targetFolder, user);
            file.setFolder(targetFolder);
        }

        // 处理重名冲突（只检查未删除的文件）
        String newName = resolveFileNameConflict(
                targetFolder,
                file.getFileName(),
                user,
                fileId
        );
        file.setFileName(newName);

        // 恢复文件
        file.setIsDeleted(false);
        file.setDeletedAt(null);
        file.setDeleteRootFolderId(null);

        fileInfoRepository.save(file);

        // 恢复用户存储空间
        long used = user.getStorageUsed() == null ? 0 : user.getStorageUsed();
        user.setStorageUsed(used + file.getFileSize());
        userRepository.save(user);
    }

    // 新增：文件重名处理
    private String resolveFileNameConflict(Folder folder, String fileName, User user, Long excludeFileId) {
        String baseName = fileName;
        String extension = "";

        // 分离文件名和扩展名
        int lastDot = fileName.lastIndexOf('.');
        if (lastDot > 0) {
            baseName = fileName.substring(0, lastDot);
            extension = fileName.substring(lastDot);
        }

        String finalName = fileName;
        int index = 1;

        // ⚠️ 关键：只查询未删除的文件（现有方法已经包含 isDeletedFalse）
        while (fileInfoRepository.findByOwnerAndFolderAndFileNameAndIsDeletedFalseAndIdNot(
                user, folder, finalName, excludeFileId).isPresent()) {
            finalName = baseName + "(" + index++ + ")" + extension;
        }

        return finalName;
    }


    private Folder ensureFolderPath(Folder originalFolder, User user) {

        // 1️⃣ 找到最近一个“未删除”的父目录
        List<Folder> path = new ArrayList<>();
        Folder curr = originalFolder;

        while (curr != null && curr.getIsDeleted()) {
            path.add(curr);
            curr = curr.getParent();
        }

        // curr 现在是一个存在的目录（或 null = 根）
        Folder parent = curr;

        // 2️⃣ 倒序创建缺失目录（从上到下）
        Collections.reverse(path);

        for (Folder toCreate : path) {
            String baseName = toCreate.getFolderName();
            String finalName = baseName;
            int index = 1;

            while (folderRepository
                    .findByParentAndFolderNameAndOwner(parent, finalName, user)
                    .isPresent()) {
                finalName = baseName + "(" + index++ + ")";
            }

            Folder newFolder = new Folder();
            newFolder.setFolderName(finalName);
            newFolder.setParent(parent);
            newFolder.setOwner(user);
            newFolder.setIsDeleted(false);
            newFolder.setDeleteRootFolderId(null);

            parent = folderRepository.save(newFolder);
        }

        return parent; // 最终可用的父目录
    }

// ==================== 清空回收站 ====================

    /**
     * 清空回收站（删除所有软删除的文件和文件夹）
     * 1. 删除所有软删除的文件（物理删除 + 数据库删除）
     * 2. 删除所有软删除的文件夹（数据库删除）
     */
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public void clearTrash(User user) {
        log.info("========== 开始清空回收站 ==========");
        log.info("👤 用户: {}", user.getUsername());

        // ==================== 1. 处理文件 ====================
        List<FileInfo> filesToDelete = fileInfoRepository.findByOwnerAndIsDeletedTrue(user);
        log.info("📊 找到 {} 个已删除的文件", filesToDelete.size());

        int deletedFileCount = 0;
        int failedFileCount = 0;
        long totalFreedSpace = 0L;

        for (FileInfo fileInfo : filesToDelete) {
            try {
                // 物理删除文件
                File physicalFile = new File(fileInfo.getFilePath());
                if (physicalFile.exists()) {
                    if (physicalFile.delete()) {
                        log.debug("  ✅ 物理文件已删除: {}", fileInfo.getFileName());
                        deletedFileCount++;
                        totalFreedSpace += fileInfo.getFileSize();
                    } else {
                        log.error("  ❌ 物理文件删除失败: {}", fileInfo.getFileName());
                        failedFileCount++;
                    }
                } else {
                    log.warn("  ⚠️ 物理文件不存在: {} (路径: {})",
                            fileInfo.getFileName(), fileInfo.getFilePath());
                    deletedFileCount++; // 文件不存在也算删除成功
                }

                // 删除数据库记录
                fileInfoRepository.delete(fileInfo);

            } catch (Exception e) {
                log.error("  ❌ 删除文件时出错: {} - {}", fileInfo.getFileName(), e.getMessage());
                failedFileCount++;
            }
        }

        // 更新用户存储空间
        if (totalFreedSpace > 0) {
            long currentUsed = user.getStorageUsed() != null ? user.getStorageUsed() : 0L;
            long newUsed = Math.max(0, currentUsed - totalFreedSpace);
            user.setStorageUsed(newUsed);
            userRepository.save(user);
            log.info("💾 释放存储空间: {}", formatFileSize(totalFreedSpace));
        }

        // ==================== 2. 处理文件夹 ====================
        List<Folder> foldersToDelete = folderRepository.findByOwnerAndIsDeletedTrue(user);
        log.info("📊 找到 {} 个已删除的文件夹", foldersToDelete.size());

        // 按ID倒序删除，确保先删除子文件夹，再删除父文件夹
        foldersToDelete.sort((f1, f2) -> Long.compare(f2.getId(), f1.getId()));

        int deletedFolderCount = 0;
        for (Folder folder : foldersToDelete) {
            try {
                folderRepository.delete(folder);
                log.debug("  🗑️ 文件夹已删除: {}", folder.getFolderName());
                deletedFolderCount++;
            } catch (Exception e) {
                log.error("  ❌ 删除文件夹失败: {} - {}", folder.getFolderName(), e.getMessage());
            }
        }

        log.info("========== 清空回收站完成 ==========");
        log.info("✅ 成功删除 {} 个文件", deletedFileCount);
        if (failedFileCount > 0) {
            log.warn("⚠️ 失败 {} 个文件", failedFileCount);
        }
        log.info("✅ 删除 {} 个文件夹", deletedFolderCount);
        log.info("💾 总共释放空间: {}", formatFileSize(totalFreedSpace));
    }


    // 获取文件夹列表
    public TrashDTO getTrash(Long userId) {

        // 1️⃣ 顶层删除文件夹
        List<Folder> trashFolders =
                folderRepository.findTrashFolders(userId);

        // 2️⃣ 单独删除文件
        List<FileInfo> trashFiles =
                fileInfoRepository.findTrashFiles(userId);

        return new TrashDTO(trashFolders, trashFiles);
    }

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

}
