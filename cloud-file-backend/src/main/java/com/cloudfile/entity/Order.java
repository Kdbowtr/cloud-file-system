package com.cloudfile.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;


import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单实体
 */
@Data
@Entity
@Table(name = "orders", indexes = {
        @Index(name = "idx_user_id", columnList = "user_id"),
        @Index(name = "idx_status", columnList = "status"),
        @Index(name = "idx_created_at", columnList = "created_at")
})
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 用户ID
     */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    /**
     * 套餐ID
     */
    @Column(name = "package_id", nullable = false, length = 50)
    private String packageId;

    /**
     * 套餐名称
     */
    @Column(name = "package_name", nullable = false, length = 100)
    private String packageName;

    /**
     * 订单类型: vip, storage
     */
    @Column(name = "type", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private OrderType type;

    /**
     * 支付金额
     */
    @Column(name = "amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    /**
     * 支付方式: alipay, wechat
     */
    @Column(name = "payment_method", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;

    /**
     * 订单状态: pending, paid, cancelled, expired
     */
    @Column(name = "status", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private OrderStatus status = OrderStatus.PENDING;

    /**
     * 第三方交易号
     */
    @Column(name = "transaction_id", length = 100)
    private String transactionId;

    /**
     * 支付时间
     */
    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    /**
     * 取消时间
     */
    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    /**
     * 过期时间
     */
    @Column(name = "expired_at")
    private LocalDateTime expiredAt;

    /**
     * 创建时间
     */
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * 更新时间
     */
    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /**
     * 订单类型枚举
     */
    public enum OrderType {
        VIP,      // VIP会员
        STORAGE   // 存储扩容
    }

    /**
     * 支付方式枚举
     */
    public enum PaymentMethod {
        ALIPAY,   // 支付宝
        WECHAT    // 微信支付
    }

    /**
     * 订单状态枚举
     */
    public enum OrderStatus {
        PENDING,   // 待支付
        PAID,      // 已支付
        CANCELLED, // 已取消
        EXPIRED    // 已过期
    }

    /**
     * 创建订单时设置过期时间
     */
    @PrePersist
    public void prePersist() {
        if (this.status == OrderStatus.PENDING && this.expiredAt == null) {
            // 订单30分钟后过期
            this.expiredAt = LocalDateTime.now().plusMinutes(30);
        }
    }
}