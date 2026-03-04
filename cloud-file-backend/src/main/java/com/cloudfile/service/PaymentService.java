package com.cloudfile.service;

import com.cloudfile.config.PackageConfig;
import com.cloudfile.dto.request.CreateOrderRequest;
import com.cloudfile.dto.response.CreateOrderResponse;
import com.cloudfile.dto.response.OrderStatusResponse;
import com.cloudfile.entity.Order;
import com.cloudfile.entity.User;
import com.cloudfile.repository.OrderRepository;
import com.cloudfile.repository.UserRepository;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Map;
/**
 * 支付服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final PackageConfig packageConfig;
    private final AlipayService alipayService;
//    private final WechatPayService wechatPayService;

    /**
     * 创建订单
     */
    @Transactional
    public CreateOrderResponse createOrder(CreateOrderRequest request, Long userId) {
        // 验证套餐
        PackageConfig.PackageInfo packageInfo = packageConfig.getPackage(request.getPackageId());
        if (packageInfo == null) {
            throw new BusinessException("无效的套餐");
        }

        // 验证金额
        if (packageInfo.getPrice().compareTo(request.getAmount()) != 0) {
            throw new BusinessException("金额不匹配");
        }

        // 创建订单
        Order order = new Order();
        order.setUserId(userId);
        order.setPackageId(request.getPackageId());
        order.setPackageName(packageInfo.getName());
        order.setType(Order.OrderType.valueOf(request.getType().toUpperCase()));
        order.setAmount(request.getAmount());
        order.setPaymentMethod(Order.PaymentMethod.valueOf(request.getPaymentMethod().toUpperCase()));
        order.setStatus(Order.OrderStatus.PENDING);

        order = orderRepository.save(order);

        // 生成支付链接
        String paymentUrl;
        try {
            if (request.getPaymentMethod().equalsIgnoreCase("alipay")) {
                paymentUrl = alipayService.createQRPayment(
                        order.getId().toString(),
                        packageInfo.getName(),
                        request.getAmount()
                );
            }
//            else if (request.getPaymentMethod().equalsIgnoreCase("wechat")) {
//                paymentUrl = wechatPayService.createPayment(
//                        order.getId().toString(),
//                        packageInfo.getName(),
//                        request.getAmount()
//                );
//            }
            else {
                throw new BusinessException("不支持的支付方式");
            }
        } catch (Exception e) {
            log.error("创建支付失败", e);
            throw new BusinessException("创建支付失败: " + e.getMessage());
        }

        // 生成二维码
        String qrcodeUrl = generateQRCode(paymentUrl);

        return CreateOrderResponse.builder()
                .orderId(order.getId())
                .qrcodeUrl(qrcodeUrl)
                .paymentUrl(paymentUrl)
                .build();
    }

    /**
     * 查询订单状态
     */
    public OrderStatusResponse getOrderStatus(Long orderId, Long userId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException("订单不存在"));

        if (!order.getUserId().equals(userId)) {
            throw new BusinessException("无权访问此订单");
        }

        return OrderStatusResponse.builder()
                .status(order.getStatus().name().toLowerCase())
                .orderId(order.getId())
                .amount(order.getAmount())
                .createdAt(order.getCreatedAt())
                .paidAt(order.getPaidAt())
                .build();
    }

    /**
     * 取消订单
     */
    @Transactional
    public void cancelOrder(Long orderId, Long userId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException("订单不存在"));

        if (!order.getUserId().equals(userId)) {
            throw new BusinessException("无权访问此订单");
        }

        if (order.getStatus() != Order.OrderStatus.PENDING) {
            throw new BusinessException("订单状态不允许取消");
        }

        order.setStatus(Order.OrderStatus.CANCELLED);
        order.setCancelledAt(LocalDateTime.now());
        orderRepository.save(order);
    }

    /**
     * 获取用户订单列表
     */
    public Page<Order> getUserOrders(Long userId, Order.OrderStatus status, Pageable pageable) {
        if (status != null) {
            return orderRepository.findByUserIdAndStatus(userId, status, pageable);
        }
        return orderRepository.findByUserId(userId, pageable);
    }

    /**
     * 处理支付宝回调
     */
    @Transactional
    public boolean handleAlipayCallback(Map<String, String> params) {
        try {
            log.info("开始处理支付宝回调...");

            // 打印所有参数用于调试
            params.forEach((key, value) -> log.debug("回调参数 {} = {}", key, value));

            String outTradeNo = params.get("out_trade_no");
            String tradeNo = params.get("trade_no");
            String tradeStatus = params.get("trade_status");
            String totalAmount = params.get("total_amount");

            if (outTradeNo == null || tradeNo == null || tradeStatus == null) {
                log.error("回调参数不完整: out_trade_no={}, trade_no={}, trade_status={}",
                        outTradeNo, tradeNo, tradeStatus);
                return false;
            }

            log.info("订单号: {}, 交易号: {}, 状态: {}, 金额: {}",
                    outTradeNo, tradeNo, tradeStatus, totalAmount);

            // 验证签名
            log.info("开始验证签名...");
            boolean signVerified = alipayService.verifyCallback(params);
            log.info("签名验证结果: {}", signVerified);

            if (!signVerified) {
                log.error("支付宝签名验证失败!");
                return false;
            }

            // 处理支付成功
            if ("TRADE_SUCCESS".equals(tradeStatus) || "TRADE_FINISHED".equals(tradeStatus)) {
                log.info("订单支付成功,开始处理...");
                handlePaymentSuccess(Long.parseLong(outTradeNo), tradeNo);
                log.info("订单处理完成");
            } else {
                log.warn("订单状态不是支付成功: {}", tradeStatus);
            }

            return true;
        } catch (NumberFormatException e) {
            log.error("订单号格式错误: {}", params.get("out_trade_no"), e);
            return false;
        } catch (Exception e) {
            log.error("处理支付宝回调失败", e);
            return false;
        }
    }

//    /**
//     * 处理微信支付回调
//     */
//    @Transactional
//    public boolean handleWechatCallback(String requestBody, HttpServletRequest request) {
//        try {
//            // 验证签名并解密
//            Map<String, Object> result = wechatPayService.handleCallback(requestBody, request);
//
//            String outTradeNo = (String) result.get("out_trade_no");
//            String tradeState = (String) result.get("trade_state");
//            String transactionId = (String) result.get("transaction_id");
//
//            if ("SUCCESS".equals(tradeState)) {
//                handlePaymentSuccess(Long.parseLong(outTradeNo), transactionId);
//            }
//
//            return true;
//        } catch (Exception e) {
//            log.error("处理微信支付回调失败", e);
//            return false;
//        }
//    }

    /**
     * 处理支付成功
     */
    @Transactional
    public void handlePaymentSuccess(Long orderId, String transactionId) {
        log.info("========== 开始处理支付成功逻辑 ==========");
        log.info("订单ID: {}, 交易号: {}", orderId, transactionId);

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> {
                    log.error("订单不存在: {}", orderId);
                    return new BusinessException("订单不存在");
                });

        log.info("找到订单: {}, 当前状态: {}", order.getId(), order.getStatus());

        // 避免重复处理
        if (order.getStatus() == Order.OrderStatus.PAID) {
            log.warn("订单 {} 已处理过,跳过", orderId);
            return;
        }

        // 更新订单状态
        log.info("更新订单状态为PAID...");
        order.setStatus(Order.OrderStatus.PAID);
        order.setPaidAt(LocalDateTime.now());
        order.setTransactionId(transactionId);
        orderRepository.save(order);
        log.info("订单状态已更新");

        // 获取套餐信息
        PackageConfig.PackageInfo packageInfo = packageConfig.getPackage(order.getPackageId());
        if (packageInfo == null) {
            log.error("套餐不存在: {}", order.getPackageId());
            return;
        }
        log.info("套餐信息: {}", packageInfo.getName());

        // 更新用户信息
        User user = userRepository.findById(order.getUserId())
                .orElseThrow(() -> {
                    log.error("用户不存在: {}", order.getUserId());
                    return new BusinessException("用户不存在");
                });

        log.info("找到用户: {}, 当前VIP状态: {}", user.getUsername(), user.getIsVip());

        if (order.getType() == Order.OrderType.VIP) {
            // VIP套餐处理
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime vipExpireAt;

            if (user.getIsVip() && user.getVipExpireAt() != null && user.getVipExpireAt().isAfter(now)) {
                // 续费: 在原有到期时间基础上延长
                vipExpireAt = user.getVipExpireAt().plusDays(packageInfo.getDuration());
                log.info("VIP续费,原到期时间: {}, 新到期时间: {}",
                        user.getVipExpireAt(), vipExpireAt);
            } else {
                // 新开通: 从现在开始计算
                vipExpireAt = now.plusDays(packageInfo.getDuration());
                log.info("新开通VIP,到期时间: {}", vipExpireAt);
            }

            user.setIsVip(true);
            user.setVipExpireAt(vipExpireAt);
            user.setStorageLimit(packageInfo.getStorage());

            log.info("VIP设置完成: isVip={}, expireAt={}, storageLimit={}",
                    true, vipExpireAt, packageInfo.getStorage());
        } else if (order.getType() == Order.OrderType.STORAGE) {
            // 存储扩容处理: 叠加购买
            Long oldLimit = user.getStorageLimit();
            Long newLimit = oldLimit + packageInfo.getStorage();
            user.setStorageLimit(newLimit);

            log.info("存储扩容: {} -> {}", oldLimit, newLimit);
        }

        userRepository.save(user);
        log.info("用户信息已更新");

        log.info("========== 订单 {} 支付成功处理完成 ==========", orderId);
    }

    /**
     * 生成二维码
     */
    private String generateQRCode(String content) {
        try {
            QRCodeWriter qrCodeWriter = new QRCodeWriter();
            BitMatrix bitMatrix = qrCodeWriter.encode(content, BarcodeFormat.QR_CODE, 300, 300);

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", outputStream);
            byte[] qrCodeBytes = outputStream.toByteArray();

            return "data:image/png;base64," + Base64.getEncoder().encodeToString(qrCodeBytes);
        } catch (Exception e) {
            log.error("生成二维码失败", e);
            throw new BusinessException("生成二维码失败");
        }
    }

    public class BusinessException extends RuntimeException {

        // 无参构造方法
        public BusinessException() {
            super();
        }

        // 接收错误消息的构造方法（你需要的核心构造方法）
        public BusinessException(String message) {
            super(message);
        }

        // 扩展：接收消息+异常原因的构造方法（便于异常追踪）
        public BusinessException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}