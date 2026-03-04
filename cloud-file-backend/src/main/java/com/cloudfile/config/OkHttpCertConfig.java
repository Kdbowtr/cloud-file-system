package com.cloudfile.config;

import okhttp3.OkHttpClient;
import okhttp3.CertificatePinner;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;

public class OkHttpCertConfig {

    // 构建带证书验证的OkHttpClient（公开API，稳定）
    public OkHttpClient createOkHttpClient() {
        // 1. 证书固定（可选，防止证书劫持）
        CertificatePinner certificatePinner = new CertificatePinner.Builder()
                .add("your-domain.com", "sha256/你的证书指纹")
                .build();

        // 2. 自定义TrustManager（示例：信任所有证书，生产环境慎用）
        X509TrustManager trustManager = new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {}

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {}

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };

        // 3. 构建SSLContext
        SSLContext sslContext = null;
        try {
            sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, new TrustManager[]{trustManager}, null);
        } catch (NoSuchAlgorithmException | KeyManagementException e) {
            throw new RuntimeException("初始化SSL上下文失败", e);
        }

        // 4. 构建OkHttpClient
        return new OkHttpClient.Builder()
                .certificatePinner(certificatePinner) // 证书固定
                .sslSocketFactory(sslContext.getSocketFactory(), trustManager)
                .build();
    }
}