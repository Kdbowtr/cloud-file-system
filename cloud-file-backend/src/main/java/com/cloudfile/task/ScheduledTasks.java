package com.cloudfile.task;

import com.cloudfile.entity.FileInfo;
import com.cloudfile.entity.Order;
import com.cloudfile.entity.User;

import com.cloudfile.repository.FileInfoRepository;
import com.cloudfile.repository.FolderRepository;
import com.cloudfile.repository.OrderRepository;
import com.cloudfile.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 定时任务
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledTasks {

    private final OrderRepository orderRepository;

    private final UserRepository userRepository;

    private final FileInfoRepository filesRepository;

    private final FolderRepository foldersRepository;

    private final RedissonClient redissonClient;


    // ========== 原有定时任务（保留不变） ==========
    /**
     * 每小时检查并过期未支付订单
     */
    @Scheduled(cron = "0 0 * * * ?") // 每小时执行一次
    @Transactional
    public void expireOrders() {
        try {
            LocalDateTime now = LocalDateTime.now();

            int count = orderRepository.updateExpiredOrders(
                    Order.OrderStatus.PENDING,
                    Order.OrderStatus.EXPIRED,
                    now
            );

            if (count > 0) {
                log.info("已过期 {} 个订单", count);
            }
        } catch (Exception e) {
            log.error("过期订单检查失败", e);
        }
    }

    /**
     * 每天凌晨检查并取消过期VIP
     */
    @Scheduled(cron = "0 0 0 * * ?") // 每天0点执行
    @Transactional
    public void expireVip() {
        try {
            LocalDateTime now = LocalDateTime.now();

            // 查询所有过期的VIP用户
            List<User> expiredVipUsers = userRepository.findByIsVipTrueAndVipExpireAtBefore(now);

            if (!expiredVipUsers.isEmpty()) {
                for (User user : expiredVipUsers) {
                    user.setIsVip(false);
                    // 恢复为普通用户存储容量 50GB
                    user.setStorageLimit(50L * 1024 * 1024 * 1024);
                }

                userRepository.saveAll(expiredVipUsers);
                log.info("已取消 {} 个过期VIP", expiredVipUsers.size());
            }
        } catch (Exception e) {
            log.error("VIP过期检查失败", e);
        }
    }

    /**
     * 每天清理过期订单数据(可选)
     * 清理30天前的已过期订单
     */
    @Scheduled(cron = "0 0 2 * * ?") // 每天凌晨2点执行
    @Transactional
    public void cleanExpiredOrders() {
        try {
            LocalDateTime thirtyDaysAgo = LocalDateTime.now().minusDays(30);

            List<Order> oldExpiredOrders = orderRepository.findByStatusAndExpiredAtBefore(
                    Order.OrderStatus.EXPIRED,
                    thirtyDaysAgo
            );

            if (!oldExpiredOrders.isEmpty()) {
                // 这里可以选择删除或归档这些订单
                // orderRepository.deleteAll(oldExpiredOrders);
                log.info("找到 {} 个30天前的过期订单可以清理", oldExpiredOrders.size());
            }
        } catch (Exception e) {
            log.error("清理过期订单失败", e);
        }
    }

    // ========== 新增：清理10天前软删除的文件/文件夹 ==========
    /**
     * 定时物理删除10天前软删的文件夹及下属文件
     * cron表达式说明：
     * - 仅凌晨1点执行：0 0 1 * * ?
     * - 每3小时执行（1/3）：0 0 1/3 * * ? （根据你的需求二选一）
     */
    @Scheduled(cron = "0 0 1 * * ?") // 推荐：仅凌晨1点（低峰期）执行，注释已修正
    public void cleanExpiredFoldersAndFiles() {
        // 1. 分布式锁：避免多实例重复执行（生产必备）
        String lockKey = "clean_expired_folders_files_lock";
        RLock lock = redissonClient.getLock(lockKey);
        try {
            // 尝试获取锁：10秒超时等待，60秒自动释放
            if (!lock.tryLock(10, 60, TimeUnit.SECONDS)) {
                log.info("其他实例正在执行过期文件/文件夹清理任务，本次跳过");
                return;
            }

            log.info("开始执行过期文件夹/文件物理删除任务");
            LocalDateTime expireTime = LocalDateTime.now().minusDays(10);

            // 2. 分批删除过期文件夹下的所有文件（核心调用你原有的batch方法）
            int totalDeletedFiles = batchDeleteExpiredFiles(expireTime);

            // 3. 分批删除过期文件夹
            int totalDeletedFolders = batchDeleteExpiredFolders(expireTime);

            log.info("过期文件/文件夹清理完成：删除文件{}条，删除文件夹{}条",
                    totalDeletedFiles, totalDeletedFolders);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("获取分布式锁失败，任务终止", e);
        } catch (Exception e) {
            log.error("过期文件/文件夹清理任务执行失败", e);
        } finally {
            // 释放分布式锁
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 分批删除10天前软删文件夹下的文件（适配你的设计：文件自身未软删，关联文件夹软删）
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    protected int batchDeleteExpiredFiles(LocalDateTime expireTime) {
        int batchSize = 1000; // 每批删除条数，可根据数据库性能调整
        int totalDeleted = 0;
        int loopCount = 0;
        final int MAX_LOOP = 1000; // 最大循环次数，防止死循环

        while (loopCount < MAX_LOOP) {
            // 步骤1：查询当前批次10天前被软删的文件夹ID（仅查ID，提升效率）
            List<Long> expiredFolderIds = foldersRepository.findTopNByIsDeletedTrueAndDeletedAtBefore(expireTime, batchSize);
            if (expiredFolderIds.isEmpty()) {
                break; // 无更多过期文件夹，退出循环
            }

            // 步骤2：递归获取这些文件夹的所有子文件夹ID（确保全量删除）
            List<Long> allSubFolderIds = expiredFolderIds.stream()
                    .flatMap(folderId -> foldersRepository.findAllSubFolderIds(folderId).stream())
                    .distinct()
                    .collect(java.util.stream.Collectors.toList());

            // 步骤3：查询这些文件夹下的文件ID（仅查ID，避免加载全量实体）
            List<Long> fileIds = filesRepository.findTopNByFolderIdIn(allSubFolderIds, batchSize);
            if (fileIds.isEmpty()) {
                loopCount++;
                continue; // 该批次文件夹下无文件，继续下一批
            }

            // 步骤4：批量物理删除文件（独立事务，失败仅回滚当前批次）
            filesRepository.deleteAllByIdInBatch(fileIds);
            totalDeleted += fileIds.size();
            loopCount++;

            log.debug("文件清理批次{}：删除{}条，累计{}条", loopCount, fileIds.size(), totalDeleted);

            // 每批删除后休眠100ms，释放数据库资源（适配高频请求场景）
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("文件清理批次休眠被中断", e);
                break;
            }
        }
        return totalDeleted;
    }

    /**
     * 分批删除10天前被软删的文件夹（配套文件删除，保持逻辑一致）
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    protected int batchDeleteExpiredFolders(LocalDateTime expireTime) {
        int batchSize = 1000;
        int totalDeleted = 0;
        int loopCount = 0;
        final int MAX_LOOP = 1000;

        while (loopCount < MAX_LOOP) {
            // 步骤1：查询当前批次10天前被软删的文件夹ID
            List<Long> expiredFolderIds = foldersRepository.findTopNByIsDeletedTrueAndDeletedAtBefore(expireTime, batchSize);
            if (expiredFolderIds.isEmpty()) {
                break;
            }

            // 步骤2：递归获取所有子文件夹ID（确保层级全删）
            List<Long> allSubFolderIds = expiredFolderIds.stream()
                    .flatMap(folderId -> foldersRepository.findAllSubFolderIds(folderId).stream())
                    .distinct()
                    .collect(java.util.stream.Collectors.toList());

            // 步骤3：批量物理删除文件夹
            foldersRepository.deleteAllByIdInBatch(allSubFolderIds);
            totalDeleted += allSubFolderIds.size();
            loopCount++;

            log.debug("文件夹清理批次{}：删除{}条，累计{}条", loopCount, allSubFolderIds.size(), totalDeleted);

            // 休眠释放资源
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("文件夹清理批次休眠被中断", e);
                break;
            }
        }
        return totalDeleted;
    }
}