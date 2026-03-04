package com.cloudfile.dto;// dto/QualityOption.java

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QualityOption {
    private String value;      // "1080p", "720p", "480p", "original"
    private String label;      // "高清 1080P", "标清 720P", etc.
    private Long fileSize;     // 文件大小（字节）
    private Integer bitrate;   // 比特率（kbps）
    private Boolean available; // 是否可用
    private Integer priority;  // 优先级（用于排序）
}