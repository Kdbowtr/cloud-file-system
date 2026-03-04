package com.cloudfile.config;// config/MediaQualityConfig.java

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Data
@Component
@ConfigurationProperties(prefix = "media")
public class MediaQualityConfig {

    /**
     * 视频清晰度配置
     */
    private Map<String, VideoQuality> videoQualities = new HashMap<>();

    /**
     * 音频音质配置
     */
    private Map<String, AudioQuality> audioQualities = new HashMap<>();

    /**
     * 转码后文件存储路径
     */
    private String transcodePath = "/data/transcoded";

    /**
     * 是否启用转码缓存
     */
    private boolean enableCache = true;

    /**
     * 转码超时时间（秒）
     */
    private int transcodeTimeout = 600;

    @Data
    public static class VideoQuality {
        private String label;           // 显示名称，如 "高清 1080P"
        private int width;              // 视频宽度
        private int height;             // 视频高度
        private String videoBitrate;    // 视频比特率，如 "2500k"
        private String audioBitrate;    // 音频比特率，如 "128k"
        private String preset;          // 编码预设，如 "fast", "medium", "slow"
        private int priority;           // 优先级，用于默认选择
    }

    @Data
    public static class AudioQuality {
        private String label;           // 显示名称，如 "高音质"
        private String bitrate;         // 比特率，如 "320k"
        private int sampleRate;         // 采样率，如 44100
        private int priority;           // 优先级
    }
}