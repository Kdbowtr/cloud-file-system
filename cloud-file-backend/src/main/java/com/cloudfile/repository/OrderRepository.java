package com.cloudfile.repository;

import com.cloudfile.entity.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单数据仓库
 */
@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    /**
     * 根据用户ID查询订单
     */
    Page<Order> findByUserId(Long userId, Pageable pageable);

    /**
     * 根据用户ID和状态查询订单
     */
    Page<Order> findByUserIdAndStatus(Long userId, Order.OrderStatus status, Pageable pageable);

    /**
     * 查询待支付订单
     */
    List<Order> findByStatusAndExpiredAtBefore(Order.OrderStatus status, LocalDateTime expiredAt);

    /**
     * 批量更新过期订单状态
     */
    @Modifying
    @Query("UPDATE Order o SET o.status = :newStatus WHERE o.status = :oldStatus AND o.expiredAt < :now")
    int updateExpiredOrders(Order.OrderStatus oldStatus, Order.OrderStatus newStatus, LocalDateTime now);
}