package com.cloudfile.service;

import com.cloudfile.entity.Folder;
import com.cloudfile.entity.User;
import com.cloudfile.entity.FileInfo;
import com.cloudfile.exception.BusinessException;
import com.cloudfile.repository.FolderRepository;
import com.cloudfile.repository.FileInfoRepository;
import com.cloudfile.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.File;
import java.time.LocalDateTime;
import java.util.*;


@Slf4j
@Service
public class FolderService {

    @Autowired
    private FolderRepository folderRepository;

    @Autowired
    private FileInfoRepository fileInfoRepository;

    @Autowired
    UserRepository userRepository;

    // 创建文件夹
    public Folder createFolder(String folderName, User owner, Long parentId) {
        System.out.println("========== 创建文件夹 ==========");
        System.out.println("文件夹名: " + folderName);
        System.out.println("所有者: " + owner.getUsername());
        System.out.println("父文件夹ID: " + parentId);

        Folder folder = new Folder();
        folder.setFolderName(folderName);
        folder.setOwner(owner);
        List<Folder> folders;

        if (parentId != null) {
            Folder parent = folderRepository.findByIdAndOwnerAndIsDeletedFalse(parentId, owner)
                    .orElseThrow(() -> new RuntimeException("父文件夹不存在"));
            folder.setParent(parent);
            folders = folderRepository.findByOwnerAndParentAndIsDeletedFalse(owner, parent);
            System.out.println("父文件夹: " + parent.getFolderName());
        }else {
            folders = folderRepository.findByOwnerAndParentIsNullAndIsDeletedFalse(owner);
        }

        for (Folder f : folders) {
            String existingFolderName = f.getFolderName();
            System.out.println(existingFolderName);

            if (existingFolderName.equals(folderName.trim())) {
                // 抛出具体的异常，包含明确的错误信息，便于问题排查
                System.out.println("创建文件夹失败: 文件名重复");
                throw new RuntimeException("创建文件夹失败: 文件名重复");
            }
        }
        Folder saved = folderRepository.save(folder);
        System.out.println("✅ 文件夹创建成功，ID: " + saved.getId());
        System.out.println("================================");

        return saved;
    }

    /**
     * 检查同级文件夹名是否重复
     */
    public boolean isFolderNameExists(String folderName, Long parentId, User owner) {
        List<Folder> siblings = parentId == null
                ? folderRepository.findByOwnerAndParentIsNullAndIsDeletedFalse(owner)
                : folderRepository.findByOwnerAndParentIdAndIsDeletedFalse(owner, parentId);

        return siblings.stream()
                .anyMatch(f -> f.getFolderName().equals(folderName.trim()));
    }

    /**
     * 搜索文件夹
     */
    public List<Folder> searchFolders(String keyword, User owner, Long folderId) {
        return folderRepository.searchFolders(keyword, owner.getId(), folderId);
    }

    /**
     * 递归创建文件夹结构
     */
    @Transactional
    public Folder createFolderRecursively(String folderName, Long parentId, User owner) {
        // 检查重名
        if (isFolderNameExists(folderName, parentId, owner)) {
            throw new RuntimeException("文件夹名称已存在: " + folderName);
        }

        return createFolder(folderName, owner, parentId);
    }
    // 获取用户的根文件夹列表
    public List<Folder> getRootFolders(User owner) {
        return folderRepository.findByOwnerAndParentIsNullAndIsDeletedFalse(owner);
    }

    // 获取子文件夹列表
    public List<Folder> getSubFolders(User owner, Long parentId) {
        if (parentId == null) {
            return getRootFolders(owner);
        }

        Folder parent = folderRepository.findByIdAndOwnerAndIsDeletedFalse(parentId, owner)
                .orElseThrow(() -> new RuntimeException("文件夹不存在"));

        return folderRepository.findByOwnerAndParentAndIsDeletedFalse(owner, parent);
    }


    // 移动文件夹
    @Transactional
    public Folder moveFolder(Long folderId,Long targetFolderId,User owner) {
        System.out.println("========== 移动文件夹 ==========");
        System.out.println("移动文件夹ID: " + folderId);
        System.out.println("目标文件夹ID: " + targetFolderId);
        Folder sourceFolder = folderRepository.findByIdAndOwnerAndIsDeletedFalse(folderId, owner).orElseThrow(() -> new RuntimeException("文件夹不存在"));
        Folder targetFolder = folderRepository.findByIdAndOwnerAndIsDeletedFalse(targetFolderId, owner).orElseThrow(() -> new RuntimeException("文件夹不存在"));
        // 3. 校验：不能移动到自身
        if (sourceFolder.getId().equals(targetFolder.getId())) {
            throw new BusinessException("不能将文件夹移动到自身目录下");
        }

        // 4. 校验：不能移动到自身的子目录（改用JPA的递归SQL查询，替代Java递归）
        boolean isSub = folderRepository.isTargetSubFolderOfSource(sourceFolder.getId(), targetFolder.getId());
        if (isSub) {
            throw new BusinessException("不能将文件夹移动到自身的子目录下");
        }

        // 5. 校验：目标文件夹是否和原父文件夹一致（避免无意义更新）
        Folder originalParent = sourceFolder.getParent();
        if (targetFolder.getId().equals(originalParent != null ? originalParent.getId() : null)) {
            log.info("目标文件夹与原父文件夹一致，无需执行移动操作");
            return sourceFolder;
        }

        sourceFolder.setParent(targetFolder);
        folderRepository.save(sourceFolder);
        log.info("文件夹移动成功，文件夹ID: {}, 新父文件夹ID: {}", folderId, targetFolderId);
        return sourceFolder;
    }

    // 重命名文件夹
    @Transactional
    public Boolean renameFolder(Long parentId, Long folderId, String newName, User owner) {
        System.out.println("========== 重命名文件夹 ==========");
        System.out.println("父文件夹ID: " + parentId);
        System.out.println("文件夹ID: " + folderId);
        System.out.println("新名称: " + newName);

        // 待更名文件夹
        Folder folder = folderRepository.findByIdAndOwnerAndIsDeletedFalse(folderId, owner)
                .orElseThrow(() -> new RuntimeException("文件夹不存在"));
        List<Folder> folders;

        // 判断是否为根目录
        if (parentId != null) {
            Folder parent = folderRepository.findByIdAndOwnerAndIsDeletedFalse(parentId, owner)
                    .orElseThrow(() -> new RuntimeException("文件夹不存在"));
            folders = folderRepository.findByOwnerAndParentAndIsDeletedFalse(owner, parent);
        }else {
            folders = folderRepository.findByOwnerAndParentIsNullAndIsDeletedFalse(owner);
        }

        //判断是否存在重名文件夹
        for (Folder f : folders) {
            String existingFolderName = f.getFolderName();
            System.out.println(existingFolderName);

            if (existingFolderName.equals(newName.trim())) {
                // 抛出具体的异常，包含明确的错误信息，便于问题排查
                System.out.println("重命名失败: 文件名重复");
                throw new RuntimeException("重命名失败: 文件名重复");
            }
        }
        System.out.println("原名称: " + folder.getFolderName());
        folder.setFolderName(newName);

        folderRepository.save(folder);
        System.out.println("✅ 重命名成功");
        System.out.println("================================");

        return true;
    }


    // ==================== 彻底删除单个文件夹 ====================

    /**
     * 彻底删除单个文件夹（包括所有子文件夹和子文件）
     * 1. 递归查询所有子文件夹ID
     * 2. 查询所有子文件夹下的文件并物理删除
     * 3. 删除所有子文件夹的数据库记录
     * 4. 删除目标文件夹的数据库记录
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteFolderCompletely(Long folderId, User user) {
        // 1️⃣ 校验：必须是回收站里的顶层文件夹
        Folder rootFolder = folderRepository
                .findByIdAndOwnerAndIsDeletedTrue(folderId, user)
                .orElseThrow(() -> new RuntimeException("文件夹不存在或未删除"));

        if (!folderId.equals(rootFolder.getDeleteRootFolderId())) {
            throw new RuntimeException("非法操作：只能彻底删除顶层文件夹");
        }

        Long rootId = rootFolder.getId();
        // 2️⃣ 删除所有子文件（物理文件 + DB）
        List<FileInfo> files =
                fileInfoRepository.findByDeleteRootFolderId(rootId);

        for (FileInfo file : files) {

            File physicalFile = new File(file.getFilePath());
            if (physicalFile.exists()) {
                if (physicalFile.delete()) {
                    System.out.println("✅ 删除物理文件: " + file.getFilePath());
                } else {
                    throw new RuntimeException("物理文件删除失败: " + file.getFilePath());
                }
            } else {
                System.out.println("⚠️ 物理文件不存在: " + file.getFilePath());
            }
        }

        // 3️⃣ 删除文件数据库记录
        fileInfoRepository.deleteByDeleteRootFolderId(rootId);

        // 4️⃣ 删除文件夹数据库记录（包括自己 + 子文件夹）
        folderRepository.deleteByDeleteRootFolderId(rootId);

        System.out.println("✅ 文件夹及其所有子内容已彻底删除");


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


    // 移动文件到文件夹
    @Transactional
    public void moveFileToFolder(Long fileId, Long targetFolderId, User owner) {
        System.out.println("========== 移动文件 ==========");
        System.out.println("文件ID: " + fileId);
        System.out.println("目标文件夹ID: " + targetFolderId);

        FileInfo file = fileInfoRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("文件不存在"));

        if (!file.getOwner().getId().equals(owner.getId())) {
            throw new RuntimeException("无权限操作该文件");
        }

        System.out.println("文件名: " + file.getFileName());

        Folder targetFolder = null;
        if (targetFolderId != null) {
            targetFolder = folderRepository.findByIdAndOwnerAndIsDeletedFalse(targetFolderId, owner)
                    .orElseThrow(() -> new RuntimeException("目标文件夹不存在"));
            System.out.println("目标文件夹: " + targetFolder.getFolderName());
        } else {
            System.out.println("目标: 根目录");
        }

        // ========== 新增：检查目标文件夹是否有同名未删除文件 ==========
        Optional<FileInfo> sameNameFile = fileInfoRepository.findByOwnerAndFolderAndFileNameAndIsDeletedFalseAndIdNot(
                owner,
                targetFolder,
                file.getFileName(),
                fileId // 排除当前要移动的文件自身
        );
        // 存在同名文件则抛异常，取消移动
        if (sameNameFile.isPresent()) {
            throw new RuntimeException("目标文件夹已存在同名文件：" + file.getFileName() + "，取消移动");
        }
        // ========== 新增结束 ==========

        file.setFolder(targetFolder);
        fileInfoRepository.save(file);

        System.out.println("✅ 文件移动成功");
        System.out.println("================================");
    }

    // ==================== 新增：获取文件夹信息（包含文件数量）====================
    public FolderInfo getFolderInfo(Long folderId, User owner) {
        Folder folder = folderRepository.findByIdAndOwnerAndIsDeletedFalse(folderId, owner)
                .orElseThrow(() -> new RuntimeException("文件夹不存在"));

        Long fileCount = fileInfoRepository.countByFolderAndIsDeletedFalse(folder);

        return new FolderInfo(folder, fileCount);
    }

    // 文件夹信息类
    public static class FolderInfo {
        private Folder folder;
        private Long fileCount;

        public FolderInfo(Folder folder, Long fileCount) {
            this.folder = folder;
            this.fileCount = fileCount;
        }

        public Folder getFolder() {
            return folder;
        }

        public Long getFileCount() {
            return fileCount;
        }
    }
}
