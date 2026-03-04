package com.cloudfile.controller;

import com.cloudfile.entity.Order;
import com.cloudfile.repository.OrderRepository;
import com.cloudfile.service.AlipayService;
import com.cloudfile.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;

/**
 * 支付调试控制器 - 用于测试和排查支付问题
 */
@Slf4j
@RestController
@RequestMapping("/api/payment/debug")
@RequiredArgsConstructor
public class PaymentDebugController {

    private final OrderRepository orderRepository;
    private final AlipayService alipayService;
    private final PaymentService paymentService;

    /**
     * 查看订单详情(调试用)
     */
    @GetMapping("/order/{orderId}")
    public Map<String, Object> getOrderDetail(@PathVariable Long orderId) {
        Order order = orderRepository.findById(orderId).orElse(null);
        Map<String, Object> result = new HashMap<>();
        result.put("order", order);
        result.put("found", order != null);
        return result;
    }

    /**
     * 手动查询支付宝订单状态
     */
    @GetMapping("/query-alipay/{orderId}")
    public Map<String, Object> queryAlipayOrder(@PathVariable Long orderId) {
        try {
            var response = alipayService.queryPayment(orderId.toString());
            Map<String, Object> result = new HashMap<>();
            result.put("success", response.isSuccess());
            result.put("code", response.getCode());
            result.put("msg", response.getMsg());
            result.put("tradeStatus", response.getTradeStatus());
            result.put("tradeNo", response.getTradeNo());
            result.put("buyerUserId", response.getBuyerUserId());
            result.put("totalAmount", response.getTotalAmount());

            log.info("支付宝订单查询结果: {}", result);
            return result;
        } catch (Exception e) {
            log.error("查询失败", e);
            Map<String, Object> result = new HashMap<>();
            result.put("error", e.getMessage());
            return result;
        }
    }

    /**
     * 手动触发支付成功处理(仅用于测试)
     */
    @PostMapping("/manual-pay/{orderId}")
    public Map<String, Object> manualPaySuccess(@PathVariable Long orderId) {
        try {
            // 先查询支付宝确认已支付
            var response = alipayService.queryPayment(orderId.toString());

            if (!response.isSuccess()) {
                return Map.of("error", "支付宝订单查询失败: " + response.getMsg());
            }

            String tradeStatus = response.getTradeStatus();
            if (!"TRADE_SUCCESS".equals(tradeStatus) && !"TRADE_FINISHED".equals(tradeStatus)) {
                return Map.of("error", "订单未支付成功,当前状态: " + tradeStatus);
            }

            // 手动触发支付成功逻辑
            paymentService.handlePaymentSuccess(orderId, response.getTradeNo());

            return Map.of("success", true, "message", "订单已手动处理为支付成功");
        } catch (Exception e) {
            log.error("手动处理支付失败", e);
            return Map.of("error", e.getMessage());
        }
    }

    /**
     * 测试回调接口 - 查看接收到的所有参数
     */
    @PostMapping("/test-callback")
    public String testCallback(HttpServletRequest request) {
        log.info("======== 收到回调测试 ========");

        // 打印所有参数
        Enumeration<String> paramNames = request.getParameterNames();
        Map<String, String> params = new HashMap<>();
        while (paramNames.hasMoreElements()) {
            String paramName = paramNames.nextElement();
            String paramValue = request.getParameter(paramName);
            params.put(paramName, paramValue);
            log.info("参数: {} = {}", paramName, paramValue);
        }

        // 打印所有请求头
        Enumeration<String> headerNames = request.getHeaderNames();
        while (headerNames.hasMoreElements()) {
            String headerName = headerNames.nextElement();
            String headerValue = request.getHeader(headerName);
            log.info("请求头: {} = {}", headerName, headerValue);
        }

        log.info("======== 回调测试结束 ========");
        return "success";
    }

    /**
     * 查看配置信息(不显示敏感信息)
     */
    @GetMapping("/config")
    public Map<String, Object> getConfig() {
        Map<String, Object> config = new HashMap<>();
        config.put("alipay_configured", alipayService != null);
        // 可以添加其他非敏感配置信息
        return config;
    }
}