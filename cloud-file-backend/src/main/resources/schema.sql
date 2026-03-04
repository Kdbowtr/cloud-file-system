/*
 Navicat Premium Dump SQL

 Source Server         : localhost_3306
 Source Server Type    : MySQL
 Source Server Version : 80042 (8.0.42)
 Source Host           : localhost:3306
 Source Schema         : cloud_file_db

 Target Server Type    : MySQL
 Target Server Version : 80042 (8.0.42)
 File Encoding         : 65001

 Date: 04/03/2026 18:27:53
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for batch_share_items
-- ----------------------------
DROP TABLE IF EXISTS `batch_share_items`;
CREATE TABLE `batch_share_items`  (
                                      `id` bigint NOT NULL AUTO_INCREMENT,
                                      `share_id` bigint NOT NULL COMMENT '分享ID',
                                      `item_type` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
                                      `item_id` bigint NOT NULL COMMENT '项目ID（文件ID或文件夹ID）',
                                      `created_at` datetime NULL DEFAULT CURRENT_TIMESTAMP,
                                      PRIMARY KEY (`id`) USING BTREE,
                                      INDEX `idx_share_id`(`share_id` ASC) USING BTREE,
                                      INDEX `idx_item`(`item_type` ASC, `item_id` ASC) USING BTREE,
                                      CONSTRAINT `fk_batch_items_share` FOREIGN KEY (`share_id`) REFERENCES `shares` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 17 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '批量分享项目关联表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Table structure for files
-- ----------------------------
DROP TABLE IF EXISTS `files`;
CREATE TABLE `files`  (
                          `id` bigint NOT NULL AUTO_INCREMENT,
                          `file_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '原始文件名',
                          `stored_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '存储文件名',
                          `file_type` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
                          `file_size` bigint NULL DEFAULT NULL COMMENT '文件大小(字节)',
                          `file_path` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
                          `md5` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
                          `user_id` bigint NOT NULL COMMENT '所有者ID',
                          `folder_id` bigint NULL DEFAULT NULL COMMENT '所属文件夹ID',
                          `is_shared` tinyint(1) NULL DEFAULT 0 COMMENT '是否共享',
                          `share_code` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
                          `share_expire_time` datetime NULL DEFAULT NULL COMMENT '分享过期时间',
                          `is_deleted` tinyint(1) NULL DEFAULT 0 COMMENT '是否删除',
                          `deleted_at` datetime NULL DEFAULT NULL COMMENT '文件软删除时间',
                          `created_at` datetime NULL DEFAULT CURRENT_TIMESTAMP,
                          `updated_at` datetime NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                          `access_at` datetime NULL DEFAULT NULL COMMENT '文件最后访问时间',
                          `accessed_at` datetime(6) NULL DEFAULT NULL,
                          `delete_root_folder_id` bigint NULL DEFAULT NULL COMMENT '如果是随文件夹删除，指向顶层删除文件夹',
                          PRIMARY KEY (`id`) USING BTREE,
                          INDEX `idx_user_id`(`user_id` ASC) USING BTREE,
                          INDEX `idx_folder_id`(`folder_id` ASC) USING BTREE,
                          INDEX `idx_md5`(`md5` ASC) USING BTREE,
                          INDEX `idx_share_code`(`share_code` ASC) USING BTREE,
                          INDEX `idx_file_name`(`file_name` ASC) USING BTREE,
                          INDEX `idx_file_user_deleted_folder`(`user_id` ASC, `is_deleted` ASC, `folder_id` ASC) USING BTREE,
                          INDEX `idx_file_delete_root`(`delete_root_folder_id` ASC) USING BTREE,
                          CONSTRAINT `files_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
                          CONSTRAINT `files_ibfk_2` FOREIGN KEY (`folder_id`) REFERENCES `folders` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 402 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Table structure for folders
-- ----------------------------
DROP TABLE IF EXISTS `folders`;
CREATE TABLE `folders`  (
                            `id` bigint NOT NULL AUTO_INCREMENT,
                            `folder_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
                            `user_id` bigint NOT NULL,
                            `parent_id` bigint NULL DEFAULT NULL,
                            `is_deleted` tinyint(1) NULL DEFAULT 0,
                            `is_shared` tinyint(1) NULL DEFAULT 0 COMMENT '是否共享（兼容旧逻辑）',
                            `deleted_at` datetime NULL DEFAULT NULL COMMENT '文件夹软删除时间',
                            `created_at` datetime NULL DEFAULT CURRENT_TIMESTAMP,
                            `updated_at` datetime NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '文件夹更新时间',
                            `delete_root_folder_id` bigint NULL DEFAULT NULL COMMENT '顶层删除文件夹为自己',
                            PRIMARY KEY (`id`) USING BTREE,
                            INDEX `idx_user_id`(`user_id` ASC) USING BTREE,
                            INDEX `idx_parent_id`(`parent_id` ASC) USING BTREE,
                            INDEX `idx_folder_user_deleted_parent`(`user_id` ASC, `is_deleted` ASC, `parent_id` ASC) USING BTREE,
                            INDEX `idx_folder_delete_root`(`delete_root_folder_id` ASC) USING BTREE,
                            CONSTRAINT `folders_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
                            CONSTRAINT `folders_ibfk_2` FOREIGN KEY (`parent_id`) REFERENCES `folders` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 121 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Table structure for orders
-- ----------------------------
DROP TABLE IF EXISTS `orders`;
CREATE TABLE `orders`  (
                           `id` bigint NOT NULL AUTO_INCREMENT COMMENT '订单ID',
                           `user_id` bigint NOT NULL COMMENT '用户ID',
                           `package_id` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '套餐ID',
                           `package_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '套餐名称',
                           `type` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '订单类型: VIP(会员)/STORAGE(存储扩容)',
                           `amount` decimal(10, 2) NOT NULL COMMENT '支付金额',
                           `payment_method` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '支付方式: ALIPAY(支付宝)/WECHAT(微信)',
                           `status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PENDING' COMMENT '订单状态: PENDING(待支付)/PAID(已支付)/CANCELLED(已取消)/EXPIRED(已过期)',
                           `transaction_id` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '第三方交易号',
                           `paid_at` datetime(6) NULL DEFAULT NULL COMMENT '支付时间',
                           `cancelled_at` datetime(6) NULL DEFAULT NULL COMMENT '取消时间',
                           `expired_at` datetime(6) NULL DEFAULT NULL COMMENT '过期时间',
                           `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间',
                           `updated_at` datetime(6) NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '更新时间',
                           PRIMARY KEY (`id`) USING BTREE,
                           INDEX `idx_user_id`(`user_id` ASC) USING BTREE,
                           INDEX `idx_status`(`status` ASC) USING BTREE,
                           INDEX `idx_created_at`(`created_at` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 16 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '订单表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Table structure for password_reset_tokens
-- ----------------------------
DROP TABLE IF EXISTS `password_reset_tokens`;
CREATE TABLE `password_reset_tokens`  (
                                          `id` bigint NOT NULL AUTO_INCREMENT,
                                          `token` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
                                          `user_id` bigint NOT NULL,
                                          `expiry_date` datetime NOT NULL,
                                          `used` tinyint(1) NULL DEFAULT 0,
                                          `created_at` datetime NULL DEFAULT CURRENT_TIMESTAMP,
                                          PRIMARY KEY (`id`) USING BTREE,
                                          UNIQUE INDEX `token`(`token` ASC) USING BTREE,
                                          INDEX `idx_token`(`token` ASC) USING BTREE,
                                          INDEX `idx_user_id`(`user_id` ASC) USING BTREE,
                                          CONSTRAINT `password_reset_tokens_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 11 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Table structure for roles
-- ----------------------------
DROP TABLE IF EXISTS `roles`;
CREATE TABLE `roles`  (
                          `id` bigint NOT NULL AUTO_INCREMENT,
                          `name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
                          PRIMARY KEY (`id`) USING BTREE,
                          UNIQUE INDEX `name`(`name` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 3 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Table structure for share_access_logs
-- ----------------------------
DROP TABLE IF EXISTS `share_access_logs`;
CREATE TABLE `share_access_logs`  (
                                      `id` bigint NOT NULL AUTO_INCREMENT,
                                      `share_id` bigint NOT NULL COMMENT '分享ID',
                                      `visitor_user_id` bigint NULL DEFAULT NULL COMMENT '访问者ID（登录用户）',
                                      `visitor_ip` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '访问者IP',
                                      `action_type` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
                                      `created_at` datetime NULL DEFAULT CURRENT_TIMESTAMP,
                                      PRIMARY KEY (`id`) USING BTREE,
                                      INDEX `idx_share_id`(`share_id` ASC) USING BTREE,
                                      INDEX `idx_visitor`(`visitor_user_id` ASC) USING BTREE,
                                      CONSTRAINT `fk_share_logs_share` FOREIGN KEY (`share_id`) REFERENCES `shares` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
                                      CONSTRAINT `fk_share_logs_user` FOREIGN KEY (`visitor_user_id`) REFERENCES `users` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 97 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '分享访问日志' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Table structure for shares
-- ----------------------------
DROP TABLE IF EXISTS `shares`;
CREATE TABLE `shares`  (
                           `id` bigint NOT NULL AUTO_INCREMENT,
                           `share_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '分享码（唯一）',
                           `share_type` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
                           `resource_id` bigint NULL DEFAULT NULL COMMENT '资源ID（文件ID或文件夹ID）',
                           `user_id` bigint NOT NULL COMMENT '分享者ID',
                           `share_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '分享名称（快照）',
                           `share_size` bigint NULL DEFAULT NULL COMMENT '分享大小（文件夹为总大小）',
                           `file_count` int NULL DEFAULT NULL COMMENT '文件数量（仅文件夹）',
                           `folder_count` int NULL DEFAULT NULL COMMENT '子文件夹数量（仅文件夹）',
                           `expire_time` datetime NULL DEFAULT NULL COMMENT '过期时间（NULL为永久）',
                           `access_password` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '访问密码（可选）',
                           `allow_save` tinyint(1) NULL DEFAULT 1 COMMENT '允许转存',
                           `allow_download` tinyint(1) NULL DEFAULT 1 COMMENT '允许下载',
                           `view_count` int NULL DEFAULT 0 COMMENT '浏览次数',
                           `save_count` int NULL DEFAULT 0 COMMENT '转存次数',
                           `download_count` int NULL DEFAULT 0 COMMENT '下载次数',
                           `is_cancelled` tinyint(1) NULL DEFAULT 0 COMMENT '是否已取消分享',
                           `created_at` datetime NULL DEFAULT CURRENT_TIMESTAMP,
                           `updated_at` datetime NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                           PRIMARY KEY (`id`) USING BTREE,
                           UNIQUE INDEX `uk_share_code`(`share_code` ASC) USING BTREE,
                           INDEX `idx_user_id`(`user_id` ASC) USING BTREE,
                           INDEX `idx_resource`(`share_type` ASC, `resource_id` ASC) USING BTREE,
                           INDEX `idx_expire`(`expire_time` ASC) USING BTREE,
                           CONSTRAINT `fk_shares_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 41 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '统一分享表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Table structure for user_roles
-- ----------------------------
DROP TABLE IF EXISTS `user_roles`;
CREATE TABLE `user_roles`  (
                               `user_id` bigint NOT NULL,
                               `role_id` bigint NOT NULL,
                               PRIMARY KEY (`user_id`, `role_id`) USING BTREE,
                               INDEX `role_id`(`role_id` ASC) USING BTREE,
                               CONSTRAINT `user_roles_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
                               CONSTRAINT `user_roles_ibfk_2` FOREIGN KEY (`role_id`) REFERENCES `roles` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Table structure for users
-- ----------------------------
DROP TABLE IF EXISTS `users`;
CREATE TABLE `users`  (
                          `id` bigint NOT NULL AUTO_INCREMENT,
                          `username` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
                          `email` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
                          `password` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
                          `storage_used` bigint NULL DEFAULT 0 COMMENT '已使用存储空间(字节)',
                          `storage_limit` bigint NULL DEFAULT 53687091200 COMMENT '存储限制(50GB)',
                          `is_vip` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否为VIP：0-非VIP，1-VIP',
                          `created_at` datetime NULL DEFAULT CURRENT_TIMESTAMP,
                          `vip_expire_at` datetime NULL DEFAULT NULL COMMENT 'VIP到期时间',
                          `updated_at` datetime NULL DEFAULT NULL COMMENT '更新时间',
                          `enabled` tinyint(1) NOT NULL DEFAULT 1 COMMENT '账号是否启用：0-禁用，1-启用',
                          PRIMARY KEY (`id`) USING BTREE,
                          UNIQUE INDEX `username`(`username` ASC) USING BTREE,
                          UNIQUE INDEX `email`(`email` ASC) USING BTREE,
                          INDEX `idx_username`(`username` ASC) USING BTREE,
                          INDEX `idx_email`(`email` ASC) USING BTREE,
                          INDEX `idx_is_vip`(`is_vip` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 22 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Triggers structure for table files
-- ----------------------------
DROP TRIGGER IF EXISTS `trg_files_deleted_at`;
delimiter ;;
CREATE TRIGGER `trg_files_deleted_at` BEFORE UPDATE ON `files` FOR EACH ROW BEGIN
    -- 仅当is_deleted从0变为1时，才设置删除时间（核心优化）
    IF OLD.is_deleted = 0 AND NEW.is_deleted = 1 THEN
        SET NEW.deleted_at = CURRENT_TIMESTAMP;
    -- 仅当is_deleted从1变为0时，才清空删除时间
    ELSEIF OLD.is_deleted = 1 AND NEW.is_deleted = 0 THEN
        SET NEW.deleted_at = NULL;
END IF;
END
;;
delimiter ;

-- ----------------------------
-- Triggers structure for table folders
-- ----------------------------
DROP TRIGGER IF EXISTS `trg_folders_deleted_at`;
delimiter ;;
CREATE TRIGGER `trg_folders_deleted_at` BEFORE UPDATE ON `folders` FOR EACH ROW BEGIN
    -- 仅当is_deleted从0变为1时，才设置删除时间（核心优化）
    IF OLD.is_deleted = 0 AND NEW.is_deleted = 1 THEN
        SET NEW.deleted_at = CURRENT_TIMESTAMP;
    -- 仅当is_deleted从1变为0时，才清空删除时间
    ELSEIF OLD.is_deleted = 1 AND NEW.is_deleted = 0 THEN
        SET NEW.deleted_at = NULL;
END IF;
END
;;
delimiter ;

SET FOREIGN_KEY_CHECKS = 1;
