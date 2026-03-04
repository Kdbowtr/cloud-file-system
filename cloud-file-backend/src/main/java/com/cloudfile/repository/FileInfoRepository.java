package com.cloudfile.repository;

import com.cloudfile.entity.FileInfo;
import com.cloudfile.entity.User;
import com.cloudfile.entity.Folder;

import org.apache.http.entity.FileEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface FileInfoRepository extends JpaRepository<FileInfo, Long> {
    // 根据所有者和文件ID查询已经删除的文件
    Optional<FileInfo> findByIdAndOwnerAndIsDeletedTrue(Long id, User owner);

    // 根据所有者查询未删除的文件
    List<FileInfo> findByOwnerAndIsDeletedFalse(User owner);

    // 根据文件id和所有者查询未删除文件
    Optional<FileInfo> findByIdAndOwnerAndIsDeletedFalse(Long fileId, User owner);

    // 根据所有者和文件夹查询未删除的文件
    List<FileInfo> findByOwnerAndFolderIdAndIsDeletedFalse(User owner, Long folderId);

    // 查询所有者和文件夹的文件
    List<FileInfo> findByOwnerAndFolder(User owner, Folder folder);

    // 查询所有者根目录的所有未删除文件
    List<FileInfo> findByOwnerAndFolderIsNullAndIsDeletedFalse(User owner);

    // 根据所有者和文件名模糊查询未删除的文件
    List<FileInfo> findByOwnerAndFileNameContainingAndIsDeletedFalse(User owner, String fileName);

    // 根据分享码查询未删除的文件
    Optional<FileInfo> findByShareCodeAndIsDeletedFalse(String shareCode);

    // 查询所有共享的文件
    List<FileInfo> findByOwnerAndIsSharedAndIsDeletedFalse(User owner,Boolean isShared);

    // 根据MD5和所有者查询文件（用于秒传）
    Optional<FileInfo> findByMd5AndOwner(String md5, User owner);

    // ==================== 修复1：新增只查询未删除文件的秒传方法 ====================
    Optional<FileInfo> findByMd5AndOwnerAndIsDeletedFalseAndFolderId(String md5, User owner,Long folderId);

    // 根据文件夹查询未删除的文件
    List<FileInfo> findByFolderAndIsDeletedFalse(Folder folder);

    List<FileInfo> findByFolderIdAndIsDeleted(Long folderId, Boolean isDeleted);

    Long countByFolderAndIsDeletedFalse(Folder folder);

    // 移动文件夹
    Optional<FileInfo> findByOwnerAndFolderAndFileNameAndIsDeletedFalseAndIdNot(User owner, Folder folder, String fileName, Long excludeFileId);

    boolean existsByOwnerIdAndFolderIdAndFileNameAndIsDeleted(Long ownerId, Long folderId,String fileName, Boolean isDeleted);

    boolean existsByOwnerIdAndFolderIsNullAndFileNameAndIsDeleted(Long ownerId, String fileName, Boolean isDeleted);

    // 查询软删除的文件
    List<FileInfo> findByOwnerAndIsDeletedTrue(User owner);

    // 获取软删除n天内的文件
    List<FileInfo> findByOwnerAndIsDeletedTrueAndDeletedAtAfter(User owner, LocalDateTime thresholdTime);

    // 获取软删除超过10天的文件
    List<FileInfo> findByOwnerAndIsDeletedTrueAndDeletedAtBefore(User owner, LocalDateTime thresholdTime);

    // 查询日期范围内未删除的文件
    List<FileInfo> findByOwnerAndIsDeletedFalseAndAccessedAtBetween(User user,LocalDateTime DaysAgo, LocalDateTime now);

    // 按分类查询未删除的文件
    List<FileInfo> findByOwnerAndFileTypeContainingAndIsDeletedFalse(User user, String type);

    /**
     * 批量软删除指定文件夹下的所有文件
     */
    @Modifying
    @Query("UPDATE FileInfo f SET f.isDeleted = true, f.deletedAt = CURRENT_TIMESTAMP WHERE f.folder.id IN :folderIds")
    int softDeleteFilesByFolderIds(@Param("folderIds") List<Long> folderIds);

    // ==================== 批量查询指定文件夹下的已删除文件 ====================
    List<FileInfo> findByFolderIdInAndIsDeletedTrue(@Param("folderIds") List<Long> folderIds);


    // 按文件夹ID查询文件（定时任务物理删除用）
    List<FileInfo> findByFolderIdIn(List<Long> folderIds);

    // 查询前N条10天前软删除的文件ID（分批删除用）
    List<Long> findTopNByIsDeletedTrueAndDeletedAtBefore(LocalDateTime expireTime, int limit);

    @Query("SELECT f FROM FileInfo f WHERE f.owner = :user AND f.isDeleted = false AND f.fileType IN :mimeTypes")
    List<FileInfo> findByUserIdAndIsDeletedFalseAndCategoryIn(
            @Param("user") User user,
            @Param("mimeTypes") Set<String> mimeTypes);

    @Query("SELECT f FROM FileInfo f WHERE f.owner = :user AND f.isDeleted = false AND f.fileType NOT IN :excludedMimes")
    List<FileInfo> findByOwnerAndIsDeletedFalseAndFileTypeNotIn(
            @Param("user") User user,
            @Param("excludedMimes") Set<String> excludedMimes);

    /**
     * 查询指定文件夹下的前N个文件ID（分批删除用）
     */
    List<Long> findTopNByFolderIdIn(List<Long> folderIds, int limit);

    /**
     * 查询指定用户、指定文件夹列表下「10天内创建」的未删除文件
     */
    @Query(value = "SELECT fi.* FROM files fi " +
            "WHERE fi.user_id = :userId " +
            "AND fi.folder_id IN :folderIds " +
            "AND fi.is_deleted = 0 " +
            "AND fi.created_at >= DATE_SUB(NOW(), INTERVAL 10 DAY)", // 10天内创建
            nativeQuery = true)
    List<FileInfo> findByFolderIdsAndUserIdAndNotDeletedIn10Days(
            @Param("folderIds") List<Long> folderIds,
            @Param("userId") Long userId
    );

    @Modifying
    @Query("""
    UPDATE FileInfo f
    SET f.isDeleted = true,
        f.deletedAt = CURRENT_TIMESTAMP,
        f.deleteRootFolderId = :rootId
    WHERE f.folder.id = :folderId
""")
    void markDeletedByFolder(@Param("folderId") Long folderId,
                             @Param("rootId") Long rootId);

    /**
     * 回收站：只显示单独删除的文件
     */
    @Query("""
    SELECT f
    FROM FileInfo f
    WHERE f.owner.id = :userId
      AND f.isDeleted = true
      AND f.deleteRootFolderId IS NULL
    ORDER BY f.deletedAt DESC
""")
    List<FileInfo> findTrashFiles(@Param("userId") Long userId);

    @Modifying
    @Query("""
    UPDATE FileInfo f
    SET f.isDeleted = false,
        f.deletedAt = null,
        f.deleteRootFolderId = null
    WHERE f.deleteRootFolderId = :rootId
""")

    void restoreByRoot(@Param("rootId") Long rootId);
    List<FileInfo> findByDeleteRootFolderId(Long rootId);

    @Modifying
    @Query("""
        DELETE FROM FileInfo f
        WHERE f.deleteRootFolderId = :rootId
    """)
    void deleteByDeleteRootFolderId(@Param("rootId") Long rootId);


    @Modifying
    @Query(value = """
    UPDATE files
    SET is_deleted = 1,
        deleted_at = CURRENT_TIMESTAMP,
        delete_root_folder_id = :rootId
    WHERE folder_id IN (
        SELECT id FROM folders WHERE delete_root_folder_id = :rootId
    )
    AND is_deleted = 0
    """, nativeQuery = true)
    void markDeletedByRootId(@Param("rootId") Long rootId);


    @Query(value = """
    WITH RECURSIVE folder_tree AS (
        SELECT id
        FROM folders
        WHERE id = :rootId

        UNION ALL

        SELECT f.id
        FROM folders f
        INNER JOIN folder_tree ft ON f.parent_id = ft.id
    )
    SELECT COALESCE(SUM(fi.file_size), 0)
    FROM files fi
    WHERE fi.is_deleted = 0
      AND fi.folder_id IN (SELECT id FROM folder_tree)
    """, nativeQuery = true)
    Long sumSizeByFolderTree(@Param("rootId") Long rootId);

    @Modifying
    @Query(value = """
    UPDATE files
    SET is_deleted = 0,
        deleted_at = NULL
    WHERE id = :fileId
    """, nativeQuery = true)
    void restoreSingleFile(@Param("fileId") Long fileId);

    @Modifying
    @Query("""
    UPDATE FileInfo f
    SET f.isDeleted = false,
        f.deletedAt = null,
        f.deleteRootFolderId = null
    WHERE f.deleteRootFolderId = :rootId
""")
    void restoreFilesByRootId(@Param("rootId") Long rootId);

        /**
     * 搜索文件：根据关键词模糊匹配文件名，可选按文件夹ID过滤
     * @param keyword 搜索关键词
     * @param folderId 文件夹ID（可为null）
     * @return 匹配的文件列表
     */
    @Query("SELECT f FROM FileInfo f WHERE f.isDeleted = false " +
            "AND f.owner.id = :userId " +
            "AND f.fileName LIKE %:keyword% " +
            "AND (:folderId IS NULL OR f.folder.id = :folderId)")
    List<FileInfo> searchFiles(
            @Param("keyword") String keyword,
            @Param("userId") Long userId,
            @Param("folderId") Long folderId
    );


}
