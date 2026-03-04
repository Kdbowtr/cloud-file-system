package com.cloudfile.service;// service/MediaTranscodeService.java

import com.cloudfile.config.MediaQualityConfig;
import com.cloudfile.dto.QualityOption;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class MediaTranscodeService {

    @Autowired
    private MediaQualityConfig mediaConfig;

    // 转码任务缓存（避免重复转码）
    private final Map<String, CompletableFuture<File>> transcodeTaskCache = new ConcurrentHashMap<>();

    // 线程池（用于异步转码）
    private final ExecutorService transcodeExecutor = Executors.newFixedThreadPool(3);

    /**
     * 获取视频清晰度列表（客户端降级模式 - 仅返回原画）
     */
    public List<QualityOption> getVideoQualities(File originalFile) {
        return Collections.singletonList(QualityOption.builder()
                .value("original")
                .label("自动")
                .fileSize(originalFile.length())
                .available(true)
                .priority(1)
                .build());
    }

    /**
     * 获取音频音质列表（仅返回原音质）
     */
    public List<QualityOption> getAudioQualities(File originalFile) {
        return Collections.singletonList(QualityOption.builder()
                .value("original")
                .label("原音质")
                .fileSize(originalFile.length())
                .available(true)
                .priority(1)
                .build());
    }

    /**
     * 获取媒体文件（直接返回原文件）
     */
    public File getMediaFile(File originalFile, String quality, boolean isVideo) {
        return originalFile;
    }
    /**
     * 视频转码
     */
    private File transcodeVideo(File originalFile, String quality) throws IOException, InterruptedException {
        MediaQualityConfig.VideoQuality config = mediaConfig.getVideoQualities().get(quality);
        if (config == null) {
            throw new IllegalArgumentException("未知的清晰度: " + quality);
        }

        File outputFile = getTranscodedFile(originalFile, quality);

        // 创建输出目录
        Files.createDirectories(outputFile.toPath().getParent());

        // 构建 FFmpeg 命令
        List<String> command = new ArrayList<>();
        command.add("ffmpeg");
        command.add("-i");
        command.add(originalFile.getAbsolutePath());

        // 视频编码参数
        command.add("-vf");
        command.add(String.format("scale=%d:%d", config.getWidth(), config.getHeight()));
        command.add("-b:v");
        command.add(config.getVideoBitrate());
        command.add("-preset");
        command.add(config.getPreset());

        // 音频编码参数
        command.add("-b:a");
        command.add(config.getAudioBitrate());

        // 输出格式
        command.add("-f");
        command.add("mp4");
        command.add("-y"); // 覆盖已存在的文件
        command.add(outputFile.getAbsolutePath());

        log.info("开始视频转码: {} -> {}", quality, outputFile.getName());
        executeFFmpegCommand(command);
        log.info("视频转码完成: {}", outputFile.getName());

        return outputFile;
    }

    /**
     * 音频转码
     */
    private File transcodeAudio(File originalFile, String quality) throws IOException, InterruptedException {
        MediaQualityConfig.AudioQuality config = mediaConfig.getAudioQualities().get(quality);
        if (config == null) {
            throw new IllegalArgumentException("未知的音质: " + quality);
        }

        File outputFile = getTranscodedFile(originalFile, quality);
        Files.createDirectories(outputFile.toPath().getParent());

        List<String> command = new ArrayList<>();
        command.add("ffmpeg");
        command.add("-i");
        command.add(originalFile.getAbsolutePath());

        // 音频编码参数
        command.add("-b:a");
        command.add(config.getBitrate());
        command.add("-ar");
        command.add(String.valueOf(config.getSampleRate()));

        // 输出格式
        command.add("-f");
        command.add("mp3");
        command.add("-y");
        command.add(outputFile.getAbsolutePath());

        log.info("开始音频转码: {} -> {}", quality, outputFile.getName());
        executeFFmpegCommand(command);
        log.info("音频转码完成: {}", outputFile.getName());

        return outputFile;
    }

    /**
     * 执行 FFmpeg 命令
     */
    private void executeFFmpegCommand(List<String> command) throws IOException, InterruptedException {
        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.redirectErrorStream(true);

        Process process = processBuilder.start();

        // 读取输出（用于调试）
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                log.debug("FFmpeg: {}", line);
            }
        }

        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new RuntimeException("FFmpeg 转码失败，退出码: " + exitCode);
        }
    }

    /**
     * 获取转码后文件路径
     */
    private File getTranscodedFile(File originalFile, String quality) {
        String originalName = originalFile.getName();
        String baseName = originalName.substring(0, originalName.lastIndexOf('.'));
        String extension = originalName.substring(originalName.lastIndexOf('.'));

        // 转码文件命名：原文件名_清晰度.扩展名
        String transcodedName = baseName + "_" + quality + extension;

        Path transcodePath = Paths.get(mediaConfig.getTranscodePath(), transcodedName);
        return transcodePath.toFile();
    }

    /**
     * 获取缓存键
     */
    private String getCacheKey(File originalFile, String quality) {
        return originalFile.getAbsolutePath() + "_" + quality;
    }

    /**
     * 获取视频信息
     */
    private VideoInfo getVideoInfo(File videoFile) throws IOException, InterruptedException {
        List<String> command = Arrays.asList(
                "ffprobe",
                "-v", "quiet",
                "-print_format", "json",
                "-show_format",
                "-show_streams",
                videoFile.getAbsolutePath()
        );

        ProcessBuilder processBuilder = new ProcessBuilder(command);
        Process process = processBuilder.start();

        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line);
            }
        }

        process.waitFor();

        // 简单的 JSON 解析（实际项目中建议使用 Jackson 或 Gson）
        return parseVideoInfo(output.toString());
    }

    /**
     * 获取音频信息
     */
    private AudioInfo getAudioInfo(File audioFile) throws IOException, InterruptedException {
        // 类似 getVideoInfo，这里简化处理
        VideoInfo info = getVideoInfo(audioFile);
        AudioInfo audioInfo = new AudioInfo();
        audioInfo.setBitrate(info.getBitrate());
        return audioInfo;
    }

    /**
     * 解析视频信息（简化版）
     */
    private VideoInfo parseVideoInfo(String json) {
        VideoInfo info = new VideoInfo();

        // 解析宽度
        Pattern widthPattern = Pattern.compile("\"width\"\\s*:\\s*(\\d+)");
        Matcher widthMatcher = widthPattern.matcher(json);
        if (widthMatcher.find()) {
            info.setWidth(Integer.parseInt(widthMatcher.group(1)));
        }

        // 解析高度
        Pattern heightPattern = Pattern.compile("\"height\"\\s*:\\s*(\\d+)");
        Matcher heightMatcher = heightPattern.matcher(json);
        if (heightMatcher.find()) {
            info.setHeight(Integer.parseInt(heightMatcher.group(1)));
        }

        // 解析比特率
        Pattern bitratePattern = Pattern.compile("\"bit_rate\"\\s*:\\s*\"(\\d+)\"");
        Matcher bitrateMatcher = bitratePattern.matcher(json);
        if (bitrateMatcher.find()) {
            info.setBitrate(Integer.parseInt(bitrateMatcher.group(1)) / 1000); // 转为 kbps
        }

        return info;
    }

    /**
     * 解析比特率字符串（如 "2500k" -> 2500）
     */
    private Integer parseBitrate(String bitrateStr) {
        if (bitrateStr == null || bitrateStr.isEmpty()) {
            return null;
        }

        String numStr = bitrateStr.replaceAll("[^0-9]", "");
        return numStr.isEmpty() ? null : Integer.parseInt(numStr);
    }

    // 内部类：视频信息
    private static class VideoInfo {
        private int width;
        private int height;
        private int bitrate; // kbps

        public int getWidth() { return width; }
        public void setWidth(int width) { this.width = width; }
        public int getHeight() { return height; }
        public void setHeight(int height) { this.height = height; }
        public int getBitrate() { return bitrate; }
        public void setBitrate(int bitrate) { this.bitrate = bitrate; }
    }

    // 内部类：音频信息
    private static class AudioInfo {
        private int bitrate; // kbps

        public int getBitrate() { return bitrate; }
        public void setBitrate(int bitrate) { this.bitrate = bitrate; }
    }
}