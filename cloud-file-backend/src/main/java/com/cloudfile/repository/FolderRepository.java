package com.cloudfile.repository;

import com.cloudfile.entity.Folder;
import com.cloudfile.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface FolderRepository extends JpaRepository<Folder, Long> {

    List<Folder> findByOwnerAndParentIdAndIsDeletedFalse(User owner, Long parentId);

    // 根据parentId查询文件夹
    List<Folder> findByParentId(Long parentId);

    List<Folder> findByParentIdAndIsDeleted(Long parentId, Boolean isDeleted);

    // 查询用户的根文件夹（没有父文件夹）
    List<Folder> findByOwnerAndParentIsNullAndIsDeletedFalse(User owner);

    // 查询指定父文件夹下的子文件夹
    List<Folder> findByOwnerAndParentAndIsDeletedFalse(User owner, Folder parent);

    // 根据ID和所有者查询文件夹
    Optional<Folder> findByIdAndOwnerAndIsDeletedFalse(Long id, User owner);

    // 获取软删除10天内的文件
    List<Folder> findByOwnerAndIsDeletedTrueAndDeletedAtAfter(User owner, LocalDateTime thresholdTime);

    // 根据ID查询文件夹（包含已删除）
    Optional<Folder> findByIdAndOwner(Long id, User owner);

    // 查询所有未删除的文件夹
    List<Folder> findByOwnerAndIsDeletedFalse(User owner);

    // 根据所有者和文件ID查询已经删除的文件夹
    Optional<Folder> findByIdAndOwnerAndIsDeletedTrue(Long id, User owner);

    // ==================== 新增：查询所有已删除的文件夹 ====================
    /**
     * 查询用户所有已删除的文件夹（用于清空回收站）
     *
     * @param user 用户
     * @return 所有已删除的文件夹
     */
    List<Folder> findByOwnerAndIsDeletedTrue(User user);

    // ==================== 递归查询相关 ====================

    /**
     * 递归查询目标文件夹的所有子文件夹ID（包括自身）
     * 仅查询未删除的文件夹，避免重复处理
     */
    @Query(value = "WITH RECURSIVE sub_folders AS (" +
            "SELECT id FROM folders WHERE id = :folderId AND is_deleted = 0 " +
            "UNION ALL " +
            "SELECT f.id FROM folders f JOIN sub_folders sf ON f.parent_id = sf.id WHERE f.is_deleted = 0) " +
            "SELECT id FROM sub_folders", nativeQuery = true)
    List<Long> findAllSubFolderIds(@Param("folderId") Long folderId);

    /**
     * 递归查询目标文件夹的所有子文件夹ID（包括自身）- 包含已删除的文件夹
     * 用于彻底删除文件夹时查询所有子文件夹
     */
    @Query(value = "WITH RECURSIVE sub_folders AS (" +
            "SELECT id FROM folders WHERE id = :folderId " +
            "UNION ALL " +
            "SELECT f.id FROM folders f JOIN sub_folders sf ON f.parent_id = sf.id) " +
            "SELECT id FROM sub_folders", nativeQuery = true)
    List<Long> findAllSubFolderIdsIncludeDeleted(@Param("folderId") Long folderId);

    // ==================== 批量操作相关 ====================

    /**
     * 批量软删除文件夹（仅更新文件夹，不处理文件）
     */
    @Modifying
    @Query("UPDATE Folder f SET f.isDeleted = true, f.deletedAt = :deleteTime WHERE f.id IN :folderIds")
    int softDeleteFolders(@Param("folderIds") List<Long> folderIds, @Param("deleteTime") LocalDateTime deleteTime);

    // ==================== 文件夹链检查 ====================

    /**
     * 判断文件/文件夹所属的文件夹链中是否有任意一个被软删
     * 用于查询时过滤不可见的内容
     */
    @Query(value = "WITH RECURSIVE folder_chain AS (" +
            "SELECT id, parent_id, is_deleted FROM folders WHERE id = :folderId " +
            "UNION ALL " +
            "SELECT f.id, f.parent_id, f.is_deleted FROM folders f " +
            "JOIN folder_chain fc ON f.id = fc.parent_id) " +
            "SELECT CASE WHEN EXISTS (SELECT 1 FROM folder_chain WHERE is_deleted = true) THEN true ELSE false END",
            nativeQuery = true)
    boolean isFolderChainDeleted(@Param("folderId") Long folderId);

    // ==================== 定时清理相关 ====================

    /**
     * 查询前N条10天前软删除的文件夹ID（分批删除用）
     */
    List<Long> findTopNByIsDeletedTrueAndDeletedAtBefore(LocalDateTime expireTime, int limit);

//    /**
//     * 查询指定文件夹下的前N个文件夹ID（分批删除用）
//     */
//    List<Long> findTopNByIdIn(List<Long> folderIds, int limit);

    @Query(value = "WITH RECURSIVE sub_folders AS (" +
            "SELECT id, parent_id FROM folders WHERE id = :targetFolderId AND is_deleted = 0 " +
            "UNION ALL " +
            "SELECT f.id, f.parent_id FROM folders f JOIN sub_folders sf ON f.id = sf.parent_id WHERE f.is_deleted = 0) " +
            "SELECT CASE WHEN EXISTS (SELECT 1 FROM sub_folders WHERE parent_id = :sourceFolderId) THEN true ELSE false END",
            nativeQuery = true)
    boolean isTargetSubFolderOfSource(@Param("sourceFolderId") Long sourceFolderId,
                                      @Param("targetFolderId") Long targetFolderId);

    /**
     * 查询指定用户「n天内创建」的顶层文件夹
     */
    @Query(value = """
        SELECT f.id
        FROM folders f
        WHERE f.user_id = :userId
          AND f.is_deleted = 1
          AND f.deleted_at >= :fromTime
          AND NOT EXISTS (
              SELECT 1
              FROM folders p
              WHERE p.id = f.parent_id
                AND p.is_deleted = 1
                AND p.deleted_at >= :fromTime
          )
        """, nativeQuery = true)
    List<Long> findTopDeletedFolderIds(
            @Param("userId") Long userId,
            @Param("fromTime") LocalDateTime fromTime
    );

    /**
     * 回收站：只显示删除的根节点
     */
    @Query("""
    SELECT f
    FROM Folder f
    WHERE f.owner.id = :userId
      AND f.isDeleted = true
      AND f.deleteRootFolderId = f.id
    ORDER BY f.deletedAt DESC
""")
    List<Folder> findTrashFolders(@Param("userId") Long userId);


    List<Folder> findByDeleteRootFolderId(Long rootId);

    @Modifying
    @Query("""
        DELETE FROM Folder f
        WHERE f.deleteRootFolderId = :rootId
    """)
    void deleteByDeleteRootFolderId(@Param("rootId") Long rootId);

    @Modifying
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
        UPDATE folders
        SET is_deleted = 1,
            deleted_at = CURRENT_TIMESTAMP,
            delete_root_folder_id = :rootId
        WHERE id IN (SELECT id FROM folder_tree)
        """, nativeQuery = true)
    void markDeletedByRootId(@Param("rootId") Long rootId);

    @Query(value = """
    WITH RECURSIVE parent_chain AS (
        SELECT id, parent_id
        FROM folders
        WHERE id = :folderId

        UNION ALL

        SELECT f.id, f.parent_id
        FROM folders f
        INNER JOIN parent_chain pc ON pc.parent_id = f.id
    )
    SELECT id FROM parent_chain
    """, nativeQuery = true)
    List<Long> findParentChainIds(@Param("folderId") Long folderId);

    @Modifying
    @Query(value = """
    UPDATE folders
    SET is_deleted = 0,
        deleted_at = NULL,
        delete_root_folder_id = NULL
    WHERE id IN (:ids)
    """, nativeQuery = true)
    void restoreFoldersByIds(@Param("ids") List<Long> ids);

    @Modifying
    @Query(value = """
    UPDATE folders
    SET is_deleted = 0,
        deleted_at = NULL,
        delete_root_folder_id = NULL
    WHERE delete_root_folder_id = :rootId
       OR id = :rootId
    """, nativeQuery = true)
    void restoreByRoot(@Param("rootId") Long rootId);


    Optional<Folder> findByParentAndFolderNameAndOwner(
            Folder parent, String folderName, User owner);

    List<Folder> findByParentAndOwner(Folder parent, User owner);

    @Modifying
    @Query("""
    UPDATE Folder f
    SET f.isDeleted = false,
        f.deletedAt = null,
        f.deleteRootFolderId = null
    WHERE f.deleteRootFolderId = :rootId
      AND f.id != :rootId
""")
    void restoreByRootId(@Param("rootId") Long rootId);

    /**
     * 查询指定父目录下的同名文件夹（只查未删除的）
     */
    Optional<Folder> findByParentAndFolderNameAndOwnerAndIsDeletedFalse(
            Folder parent,
            String folderName,
            User owner
    );

    boolean existsByOwnerIdAndParentIdAndFolderNameAndIsDeleted(Long ownerId, Long parentId, String folderName,Boolean isDeleted);

    boolean existsByOwnerIdAndParentIsNullAndFolderNameAndIsDeleted(Long ownerId, String folderName, Boolean isDeleted);

            /**
     * 搜索文件夹：根据关键词模糊匹配文件名，可选按文件夹ID过滤
     * @param keyword 搜索关键词
     * @param folderId 文件夹ID（可为null）
     * @return 匹配的文件夹列表
     */
    @Query("SELECT f FROM Folder f WHERE f.isDeleted = false " +
            "AND f.owner.id = :userId " +
            "AND f.folderName LIKE %:keyword% " +
            "AND (:folderId IS NULL OR f.parent.id = :folderId)")
    List<Folder> searchFolders(
            @Param("keyword") String keyword,
            @Param("userId") Long userId,
            @Param("folderId") Long folderId
    );
}
