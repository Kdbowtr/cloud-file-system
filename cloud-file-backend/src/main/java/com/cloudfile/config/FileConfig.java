package com.cloudfile.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import java.nio.file.Paths;

@Configuration
public class FileConfig {
    @Value("${file.upload.root-path}")
    private String uploadRootPath;

    // 提供获取完整文件路径的方法
    public String getFullFilePath(String relativePath) {
        // 处理相对路径中的 .\ 前缀（避免重复拼接）
        String cleanPath = relativePath.replaceFirst("^\\.\\\\", "");
        // 拼接并标准化路径
        return Paths.get(uploadRootPath, cleanPath).toString();
    }
}