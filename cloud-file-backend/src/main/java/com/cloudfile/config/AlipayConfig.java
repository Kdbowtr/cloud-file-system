package com.cloudfile.config;

import com.alipay.api.AlipayClient;
import com.alipay.api.DefaultAlipayClient;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 支付宝配置类
 */
@Configuration
public class AlipayConfig {

    // 沙箱APPID（替换为你的）
    @Value("${alipay.app-id}")
    private String appId;
    // 项目启动时打印AppID，验证是否读取成功
    @PostConstruct
    public void printConfig() {
        System.out.println("当前使用的支付宝AppID：" + appId); // 启动后看控制台输出
    }

    // 商户私钥（替换为你的，PKCS8格式）
    @Value("${alipay.merchant-private-key}")
    private String merchantPrivateKey;

    // 支付宝公钥（替换为你的，不是应用公钥）
    @Value("${alipay.alipay-public-key}")
    private String alipayPublicKey;

    // 沙箱网关
    @Value("${alipay.gateway-url}")
    private String gatewayUrl;

    // 支付成功前端跳转地址
    @Value("${alipay.return-url}")
    private String returnUrl;

    // 异步回调地址
    @Value("${alipay.notify-url}")
    private String notifyUrl;

    /**
     * 初始化支付宝客户端
     */
    @Bean
    public AlipayClient alipayClient() {
        return new DefaultAlipayClient(
                gatewayUrl,
                appId,
                merchantPrivateKey,
                "json",
                "UTF-8",
                alipayPublicKey,
                "RSA2" // 签名方式固定为RSA2
        );
    }

    public String getAppId() {
        return appId;
    }

    public void setAppId(String appId) {
        this.appId = appId;
    }

    public String getMerchantPrivateKey() {
        return merchantPrivateKey;
    }

    public void setMerchantPrivateKey(String merchantPrivateKey) {
        this.merchantPrivateKey = merchantPrivateKey;
    }

    public String getAlipayPublicKey() {
        return alipayPublicKey;
    }

    public void setAlipayPublicKey(String alipayPublicKey) {
        this.alipayPublicKey = alipayPublicKey;
    }

    public String getGatewayUrl() {
        return gatewayUrl;
    }

    public void setGatewayUrl(String gatewayUrl) {
        this.gatewayUrl = gatewayUrl;
    }

    public String getReturnUrl() {
        return returnUrl;
    }

    public void setReturnUrl(String returnUrl) {
        this.returnUrl = returnUrl;
    }

    public String getNotifyUrl() {
        return notifyUrl;
    }

    public void setNotifyUrl(String notifyUrl) {
        this.notifyUrl = notifyUrl;
    }
}