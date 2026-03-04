package com.cloudfile.controller;


import com.cloudfile.dto.request.CreateOrderRequest;
import com.cloudfile.dto.response.CreateOrderResponse;
import com.cloudfile.dto.response.OrderStatusResponse;
import com.cloudfile.entity.Order;
import com.cloudfile.entity.User;
import com.cloudfile.service.PaymentService;
import com.cloudfile.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;

/**
 * 支付控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/payment")
@RequiredArgsConstructor
public class PaymentController {


    private final PaymentService paymentService;

    @Autowired
    private UserService userService;
    /**
     * 创建订单
     */
    @PostMapping("/create-order")
    public ResponseEntity<CreateOrderResponse> createOrder(
            @Valid @RequestBody CreateOrderRequest request,
            Authentication authentication) {
        String username = getUsernameFromAuthentication(authentication);

        log.info("用户 {} 创建订单: {}", username, request);
        User user = userService.getUserInfo(username);
        CreateOrderResponse response = paymentService.createOrder(
                request,
                user.getId()
        );

        return ResponseEntity.ok(response);
    }

    /**
     * 查询订单状态
     */
    @GetMapping("/order-status/{orderId}")
    public ResponseEntity<OrderStatusResponse> getOrderStatus(
            @PathVariable Long orderId,
            Authentication authentication) {
        String username = getUsernameFromAuthentication(authentication);
        User user = userService.getUserInfo(username);

        OrderStatusResponse response = paymentService.getOrderStatus(
                orderId,
                user.getId()
        );

        return ResponseEntity.ok(response);
    }

    /**
     * 取消订单
     */
    @PostMapping("/cancel-order/{orderId}")
    public ResponseEntity<Map<String, String>> cancelOrder(
            @PathVariable Long orderId,
            Authentication authentication) {
        String username = getUsernameFromAuthentication(authentication);
        User user = userService.getUserInfo(username);
        paymentService.cancelOrder(orderId, user.getId());

        return ResponseEntity.ok(Map.of("message", "订单已取消"));
    }

    /**
     * 获取订单列表
     */
    @GetMapping("/orders")
    public ResponseEntity<Page<Order>> getOrders(
            @RequestParam(required = false) Order.OrderStatus status,
            Pageable pageable,
            Authentication authentication) {
        String username = getUsernameFromAuthentication(authentication);
        User user = userService.getUserInfo(username);
        Page<Order> orders = paymentService.getUserOrders(
                user.getId(),
                status,
                pageable
        );

        return ResponseEntity.ok(orders);
    }

    /**
     * 支付宝支付回调
     */
    @PostMapping("/callback/alipay")
    public String alipayCallback(HttpServletRequest request) {
        log.info("========== 收到支付宝回调 ==========");

        try {
            // 获取所有请求参数
            Map<String, String> params = new HashMap<>();
            Enumeration<String> parameterNames = request.getParameterNames();

            while (parameterNames.hasMoreElements()) {
                String paramName = parameterNames.nextElement();
                String paramValue = request.getParameter(paramName);
                params.put(paramName, paramValue);
            }

            // 打印关键参数用于调试
            log.info("回调参数: out_trade_no={}, trade_no={}, trade_status={}, total_amount={}",
                    params.get("out_trade_no"),
                    params.get("trade_no"),
                    params.get("trade_status"),
                    params.get("total_amount"));

            // 移除sign_type参数(如果存在)
            params.remove("sign_type");

            // 处理回调
            boolean success = paymentService.handleAlipayCallback(params);

            if (success) {
                log.info("支付宝回调处理成功");
                return "success";
            } else {
                log.error("支付宝回调处理失败");
                return "fail";
            }
        } catch (Exception e) {
            log.error("处理支付宝回调失败", e);
            return "fail";
        }
    }

    /**
     * 支付宝同步回调(页面跳转)
     */
    @GetMapping("/callback/alipay/return")
    public String alipayReturn(HttpServletRequest request) {
        log.info("========== 收到支付宝同步回调 ==========");

        // 获取参数
        Map<String, String> params = new HashMap<>();
        Enumeration<String> parameterNames = request.getParameterNames();

        while (parameterNames.hasMoreElements()) {
            String paramName = parameterNames.nextElement();
            String paramValue = request.getParameter(paramName);
            params.put(paramName, paramValue);
            log.info("同步回调参数: {} = {}", paramName, paramValue);
        }

        // 重定向到前端支付结果页
        String outTradeNo = params.get("out_trade_no");
        return "redirect:/payment/result?orderId=" + outTradeNo;
    }
    /**
     * 微信支付回调
     */
//    @PostMapping("/callback/wechat")
//    public ResponseEntity<Map<String, String>> wechatCallback(
//            @RequestBody String requestBody,
//            HttpServletRequest request) {
//        try {
//            log.info("收到微信支付回调");
//
//            boolean success = paymentService.handleWechatCallback(
//                    requestBody,
//                    request
//            );
//
//            if (success) {
//                return ResponseEntity.ok(Map.of("code", "SUCCESS", "message", "成功"));
//            } else {
//                return ResponseEntity.badRequest()
//                        .body(Map.of("code", "FAIL", "message", "处理失败"));
//            }
//        } catch (Exception e) {
//            log.error("处理微信支付回调失败", e);
//            return ResponseEntity.status(500)
//                    .body(Map.of("code", "FAIL", "message", "处理失败"));
//        }
//    }


    /**
     * 转换请求参数
     */
    private Map<String, String> convertRequestParams(HttpServletRequest request) {
        Map<String, String> params = new java.util.HashMap<>();
        request.getParameterMap().forEach((key, values) -> {
            if (values.length > 0) {
                params.put(key, values[0]);
            }
        });
        return params;
    }
    // ==================== 辅助方法：从 Authentication 获取用户名 ====================
    private String getUsernameFromAuthentication(Authentication authentication) {
        if (authentication == null) {
            throw new RuntimeException("未登录");
        }

        Object principal = authentication.getPrincipal();

        if (principal instanceof org.springframework.security.core.userdetails.User) {
            return ((org.springframework.security.core.userdetails.User) principal).getUsername();
        } else if (principal instanceof String) {
            return (String) principal;
        } else {
            throw new RuntimeException("无法识别的认证信息");
        }
    }
}