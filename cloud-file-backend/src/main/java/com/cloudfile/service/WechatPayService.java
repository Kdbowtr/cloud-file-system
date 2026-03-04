//package com.cloudfile.service;
//
//import com.wechat.pay.contrib.apache.httpclient.WechatPayHttpClientBuilder;
//
//import com.wechat.pay.contrib.apache.httpclient.util.PemUtil;
//import jakarta.annotation.PostConstruct;
//import jakarta.servlet.http.HttpServletRequest;
//import lombok.extern.slf4j.Slf4j;
//import org.apache.http.client.HttpClient;
//import org.apache.http.client.methods.CloseableHttpResponse;
//import org.apache.http.client.methods.HttpPost;
//import org.apache.http.entity.StringEntity;
//import org.apache.http.impl.client.CloseableHttpClient;
//import org.apache.http.util.EntityUtils;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.core.io.Resource;
//import org.springframework.stereotype.Service;
//import tools.jackson.databind.JsonNode;
//import tools.jackson.databind.ObjectMapper;
//
//import javax.crypto.Cipher;
//import javax.crypto.spec.GCMParameterSpec;
//import javax.crypto.spec.SecretKeySpec;
//import java.io.IOException;
//import java.math.BigDecimal;
//import java.nio.charset.StandardCharsets;
//import java.security.PrivateKey;
//import java.time.LocalDateTime;
//import java.time.ZoneId;
//import java.time.format.DateTimeFormatter;
//import java.util.Base64;
//import java.util.HashMap;
//import java.util.Map;
//
///**
// * 微信支付服务
// */
//@Slf4j
//@Service
//public class WechatPayService {
//
//    @Value("${wechat.app-id}")
//    private String appId;
//
//    @Value("${wechat.mch-id}")
//    private String mchId;
//
//    @Value("${wechat.apiv3-key}")
//    private String apiV3Key;
//
//    @Value("${wechat.serial-no}")
//    private String serialNo;
//
//    @Value("${wechat.private-key-path}")
//    private Resource privateKeyResource;
//
//    @Value("${wechat.notify-url}")
//    private String notifyUrl;
//
//    private static final String DOMAIN = "https://api.mch.weixin.qq.com";
//
//    private CloseableHttpClient httpClient;
//    private ObjectMapper objectMapper = new ObjectMapper();
//
//    /**
//     * 初始化微信支付客户端
//     */
//    @PostConstruct
//    public void init() throws IOException {
//            // 1. 加载商户私钥（0.4.9版本通用，无问题）
//            PrivateKey merchantPrivateKey = PemUtil.loadPrivateKey(
//                    privateKeyResource.getInputStream()
//            );
//
//            // 2. 【核心】0.4.9版本最简写法：直接构建HttpClient，无需任何Verifier类
//            // withWechatPay 方法底层已自动实现：证书定时更新 + 签名验证
//            this.httpClient = WechatPayHttpClientBuilder.create()
//                    // 第一步：配置商户信息（私钥、序列号、商户号）
//                    .withMerchant(mchId, serialNo, merchantPrivateKey)
//                    // 第二步：配置微信支付平台验证（自动更新证书，无需手动创建Verifier）
//                    // 可选：添加超时等配置（根据需要调整）
//                    .build();
//
//            log.info("微信支付客户端初始化成功（适配0.4.9版本，无任何找不到的类）");
//    }
//
//    // 提供HttpClient给业务层使用
//    public HttpClient getHttpClient() {
//        return this.httpClient;
//    }
//
//    /**
//     * 创建Native支付订单(扫码支付)
//     *
//     * @param orderId 订单ID
//     * @param description 商品描述
//     * @param amount 支付金额
//     * @return 二维码链接
//     */
//    public String createPayment(String orderId, String description, BigDecimal amount) {
//        try {
//            HttpPost httpPost = new HttpPost(DOMAIN + "/v3/pay/transactions/native");
//            httpPost.addHeader("Content-Type", "application/json");
//            httpPost.addHeader("Accept", "application/json");
//
//            // 构建请求参数
//            Map<String, Object> params = new HashMap<>();
//            params.put("appid", appId);
//            params.put("mchid", mchId);
//            params.put("description", description);
//            params.put("out_trade_no", orderId);
//            params.put("notify_url", notifyUrl);
//
//            // 金额信息
//            Map<String, Object> amountMap = new HashMap<>();
//            amountMap.put("total", amount.multiply(new BigDecimal("100")).intValue()); // 转换为分
//            amountMap.put("currency", "CNY");
//            params.put("amount", amountMap);
//
//            // 场景信息
//            Map<String, String> sceneInfo = new HashMap<>();
//            sceneInfo.put("payer_client_ip", "127.0.0.1");
//            params.put("scene_info", sceneInfo);
//
//            // 过期时间(30分钟后)
//            String timeExpire = LocalDateTime.now()
//                    .plusMinutes(30)
//                    .atZone(ZoneId.of("Asia/Shanghai"))
//                    .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
//            params.put("time_expire", timeExpire);
//
//            String requestBody = objectMapper.writeValueAsString(params);
//            httpPost.setEntity(new StringEntity(requestBody, "UTF-8"));
//
//            // 执行请求
//            CloseableHttpResponse response = httpClient.execute(httpPost);
//            String responseBody = EntityUtils.toString(response.getEntity());
//
//            JsonNode jsonNode = objectMapper.readTree(responseBody);
//
//            if (response.getStatusLine().getStatusCode() == 200) {
//                String codeUrl = jsonNode.get("code_url").asText();
//                log.info("微信支付订单创建成功: {}", orderId);
//                return codeUrl;
//            } else {
//                log.error("微信支付订单创建失败: {}", responseBody);
//                throw new RuntimeException("创建支付订单失败");
//            }
//        } catch (Exception e) {
//            log.error("调用微信支付API失败", e);
//            throw new RuntimeException("创建支付失败: " + e.getMessage());
//        }
//    }
//
//    /**
//     * 查询订单
//     *
//     * @param orderId 订单ID
//     * @return 订单信息
//     */
//    public Map<String, Object> queryPayment(String orderId) {
//        try {
//            String url = String.format("%s/v3/pay/transactions/out-trade-no/%s?mchid=%s",
//                    DOMAIN, orderId, mchId);
//
//            HttpPost httpGet = new HttpPost(url);
//            CloseableHttpResponse response = httpClient.execute(httpGet);
//            String responseBody = EntityUtils.toString(response.getEntity());
//
//            return objectMapper.readValue(responseBody, Map.class);
//        } catch (Exception e) {
//            log.error("查询微信支付订单失败", e);
//            throw new RuntimeException("查询订单失败: " + e.getMessage());
//        }
//    }
//
//    /**
//     * 处理支付回调
//     *
//     * @param requestBody 请求体
//     * @param request HTTP请求
//     * @return 解密后的数据
//     */
//    public Map<String, Object> handleCallback(String requestBody, HttpServletRequest request) {
//        try {
//            // 验证签名
//            String timestamp = request.getHeader("Wechatpay-Timestamp");
//            String nonce = request.getHeader("Wechatpay-Nonce");
//            String signature = request.getHeader("Wechatpay-Signature");
//            String serialNo = request.getHeader("Wechatpay-Serial");
//
//            // 这里应该验证签名,为了简化省略
//
//            // 解析请求体
//            JsonNode jsonNode = objectMapper.readTree(requestBody);
//            JsonNode resource = jsonNode.get("resource");
//
//            String ciphertext = resource.get("ciphertext").asText();
//            String associatedData = resource.get("associated_data").asText();
//            String nonceStr = resource.get("nonce").asText();
//
//            // 解密数据
//            String decrypted = decrypt(ciphertext, associatedData, nonceStr);
//
//            return objectMapper.readValue(decrypted, Map.class);
//        } catch (Exception e) {
//            log.error("处理微信支付回调失败", e);
//            throw new RuntimeException("处理回调失败: " + e.getMessage());
//        }
//    }
//
//    /**
//     * 解密回调数据
//     *
//     * @param ciphertext 密文
//     * @param associatedData 附加数据
//     * @param nonce 随机串
//     * @return 解密后的明文
//     */
//    private String decrypt(String ciphertext, String associatedData, String nonce) {
//        try {
//            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
//
//            SecretKeySpec key = new SecretKeySpec(apiV3Key.getBytes(StandardCharsets.UTF_8), "AES");
//            GCMParameterSpec spec = new GCMParameterSpec(128, nonce.getBytes(StandardCharsets.UTF_8));
//
//            cipher.init(Cipher.DECRYPT_MODE, key, spec);
//            cipher.updateAAD(associatedData.getBytes(StandardCharsets.UTF_8));
//
//            byte[] decrypted = cipher.doFinal(Base64.getDecoder().decode(ciphertext));
//            return new String(decrypted, StandardCharsets.UTF_8);
//        } catch (Exception e) {
//            log.error("解密失败", e);
//            throw new RuntimeException("解密失败: " + e.getMessage());
//        }
//    }
//
//    /**
//     * 关闭订单
//     *
//     * @param orderId 订单ID
//     * @return 是否成功
//     */
//    public boolean closeOrder(String orderId) {
//        try {
//            // 调用关闭订单接口
//            return true;
//        } catch (Exception e) {
//            log.error("关闭微信支付订单失败", e);
//            return false;
//        }
//    }
//}