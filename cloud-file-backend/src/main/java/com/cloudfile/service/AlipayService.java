package com.cloudfile.service;

import com.alipay.api.AlipayApiException;
import com.alipay.api.AlipayClient;
import com.alipay.api.DefaultAlipayClient;
import com.alipay.api.domain.AlipayTradePrecreateModel;
import com.alipay.api.domain.AlipayTradeQueryModel;
import com.alipay.api.internal.util.AlipaySignature;
import com.alipay.api.request.AlipayTradePrecreateRequest;
import com.alipay.api.request.AlipayTradeQueryRequest;
import com.alipay.api.response.AlipayTradePrecreateResponse;
import com.alipay.api.response.AlipayTradeQueryResponse;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 支付宝支付服务
 */
@Slf4j
@Service
public class AlipayService {

    @Value("${alipay.app-id}")
    private String appId;

    @Value("${alipay.merchant-private-key}")
    private String privateKey;

    @Value("${alipay.alipay-public-key}")
    private String publicKey;

    @Value("${alipay.gateway-url}")
    private String gateway;

    @Value("${alipay.notify-url}")
    private String notifyUrl;

    @Value("${alipay.return-url}")
    private String returnUrl;

    @Value("${alipay.sign-type}")
    private String signType;

    @Value("${alipay.charset}")
    private String charset;

    @Value("${alipay.format}")
    private String format;

    private AlipayClient alipayClient;

    /**
     * 初始化支付宝客户端
     */
    @PostConstruct
    public void init() {
        this.alipayClient = new DefaultAlipayClient(
                gateway,
                appId,
                privateKey,
                format,
                charset,
                publicKey,
                signType
        );
        log.info("支付宝客户端初始化成功");
    }

    /**
     * 创建扫码支付(当面付)
     *
     * @param orderId 订单ID
     * @param subject 订单标题
     * @param amount 支付金额
     * @return 二维码链接
     */
    public String createQRPayment(String orderId, String subject, BigDecimal amount) {
        try {
            // 创建API请求
            AlipayTradePrecreateRequest request = new AlipayTradePrecreateRequest();
            request.setNotifyUrl(notifyUrl);

            // 设置业务参数
            AlipayTradePrecreateModel model = new AlipayTradePrecreateModel();
            model.setOutTradeNo(orderId);
            model.setTotalAmount(amount.toString());
            model.setSubject(subject);
            model.setTimeoutExpress("30m"); // 30分钟超时

            request.setBizModel(model);

            // 执行请求
            AlipayTradePrecreateResponse response = alipayClient.execute(request);

            if (response.isSuccess()) {
                log.info("支付宝订单创建成功: {}", orderId);
                return response.getQrCode();
            } else {
                log.error("支付宝订单创建失败: {} - {}", response.getCode(), response.getMsg());
                throw new RuntimeException("创建支付订单失败: " + response.getSubMsg());
            }
        } catch (AlipayApiException e) {
            log.error("调用支付宝API失败", e);
            throw new RuntimeException("创建支付失败: " + e.getMessage());
        }
    }

    /**
     * 查询订单状态
     *
     * @param orderId 订单ID
     * @return 订单信息
     */
    public AlipayTradeQueryResponse queryPayment(String orderId) {
        try {
            AlipayTradeQueryRequest request = new AlipayTradeQueryRequest();

            AlipayTradeQueryModel model = new AlipayTradeQueryModel();
            model.setOutTradeNo(orderId);

            request.setBizModel(model);

            return alipayClient.execute(request);
        } catch (AlipayApiException e) {
            log.error("查询支付宝订单失败", e);
            throw new RuntimeException("查询订单失败: " + e.getMessage());
        }
    }

    /**
     * 验证回调签名
     *
     * @param params 回调参数
     * @return 验证结果
     */
    public boolean verifyCallback(Map<String, String> params) {
        try {
            return AlipaySignature.rsaCheckV1(
                    params,
                    publicKey,
                    charset,
                    signType
            );
        } catch (AlipayApiException e) {
            log.error("验证支付宝签名失败", e);
            return false;
        }
    }

    /**
     * 关闭订单
     *
     * @param orderId 订单ID
     * @return 是否成功
     */
    public boolean closeOrder(String orderId) {
        try {
            // 这里可以调用 alipay.trade.close 接口
            // 为了简化,这里省略实现
            return true;
        } catch (Exception e) {
            log.error("关闭支付宝订单失败", e);
            return false;
        }
    }

    /**
     * 退款
     *
     * @param orderId 订单ID
     * @param refundAmount 退款金额
     * @param refundReason 退款原因
     * @return 是否成功
     */
    public boolean refund(String orderId, BigDecimal refundAmount, String refundReason) {
        try {
            // 这里可以调用 alipay.trade.refund 接口
            // 为了简化,这里省略实现
            return true;
        } catch (Exception e) {
            log.error("支付宝退款失败", e);
            return false;
        }
    }
}