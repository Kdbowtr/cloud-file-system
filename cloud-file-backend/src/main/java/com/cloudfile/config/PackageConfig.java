package com.cloudfile.config;

import lombok.Data;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * 套餐配置
 */
@Component
public class PackageConfig {

    private static final Map<String, PackageInfo> PACKAGES = new HashMap<>();

    static {
        // VIP套餐
        PACKAGES.put("vip_month", PackageInfo.builder()
                .id("vip_month")
                .name("VIP月卡")
                .price(new BigDecimal("19.9"))
                .duration(30)
                .storage(200L * 1024 * 1024 * 1024) // 200GB
                .build());

        PACKAGES.put("vip_season", PackageInfo.builder()
                .id("vip_season")
                .name("VIP季卡")
                .price(new BigDecimal("49.9"))
                .duration(90)
                .storage(200L * 1024 * 1024 * 1024)
                .build());

        PACKAGES.put("vip_year", PackageInfo.builder()
                .id("vip_year")
                .name("VIP年卡")
                .price(new BigDecimal("168.0"))
                .duration(365)
                .storage(200L * 1024 * 1024 * 1024)
                .build());

        // 存储扩容套餐
        PACKAGES.put("storage_50", PackageInfo.builder()
                .id("storage_50")
                .name("50GB扩容包")
                .price(new BigDecimal("9.9"))
                .storage(50L * 1024 * 1024 * 1024)
                .build());

        PACKAGES.put("storage_100", PackageInfo.builder()
                .id("storage_100")
                .name("100GB扩容包")
                .price(new BigDecimal("18.0"))
                .storage(100L * 1024 * 1024 * 1024)
                .build());

        PACKAGES.put("storage_500", PackageInfo.builder()
                .id("storage_500")
                .name("500GB扩容包")
                .price(new BigDecimal("78.0"))
                .storage(500L * 1024 * 1024 * 1024)
                .build());
    }

    /**
     * 获取套餐信息
     */
    public PackageInfo getPackage(String packageId) {
        return PACKAGES.get(packageId);
    }

    /**
     * 获取所有套餐
     */
    public Map<String, PackageInfo> getAllPackages() {
        return new HashMap<>(PACKAGES);
    }

    /**
     * 套餐信息
     */
    @Data
    @lombok.Builder
    public static class PackageInfo {
        private String id;
        private String name;
        private BigDecimal price;
        private Integer duration; // VIP天数,存储扩容为null
        private Long storage;     // 存储空间(字节)
    }
}