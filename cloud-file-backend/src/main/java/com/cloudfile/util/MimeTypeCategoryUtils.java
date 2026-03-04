package com.cloudfile.util;

import java.util.HashSet;
import java.util.Set;

/**
 * MIME类型分类工具类
 */
public class MimeTypeCategoryUtils {
    // 定义文档类MIME类型集合（包含你需要的pdf、doc、docx、excel、txt等）
    private static final Set<String> DOCUMENT_MIME_TYPES = new HashSet<>();
    // 图片类MIME类型
    private static final Set<String> IMAGE_MIME_TYPES = new HashSet<>();
    // 视频类MIME类型
    private static final Set<String> VIDEO_MIME_TYPES = new HashSet<>();
    // 音频类MIME类型
    private static final Set<String> AUDIO_MIME_TYPES = new HashSet<>();
    // 压缩包类MIME类型
    private static final Set<String> ARCHIVE_MIME_TYPES = new HashSet<>();

    private static final Set<String> ALL_CATEGORIZED_MIMES = new HashSet<>();
    // 静态初始化映射规则
    static {
        // 文档类：txt、pdf、doc、docx、xls、xlsx等
        DOCUMENT_MIME_TYPES.add("text/plain"); // txt
        DOCUMENT_MIME_TYPES.add("application/pdf"); // pdf
        DOCUMENT_MIME_TYPES.add("application/msword"); // doc
        DOCUMENT_MIME_TYPES.add("application/vnd.openxmlformats-officedocument.wordprocessingml.document"); // docx
        DOCUMENT_MIME_TYPES.add("officedocument.wordprocessingml.document"); // docx
        DOCUMENT_MIME_TYPES.add("application/vnd.ms-excel"); // xls
        DOCUMENT_MIME_TYPES.add("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"); // xlsx
        DOCUMENT_MIME_TYPES.add("application/vnd.openxmlformats-officedocument.presentationml.presentation"); // pptx
        DOCUMENT_MIME_TYPES.add("application/vnd.ms-powerpoint"); // ppt

        // 图片类（可根据需要补充）
        IMAGE_MIME_TYPES.add("image/jpeg");
        IMAGE_MIME_TYPES.add("image/png");
        IMAGE_MIME_TYPES.add("image/gif");

        // 视频类
        VIDEO_MIME_TYPES.add("video/mp4");
        VIDEO_MIME_TYPES.add("video/quicktime");

        // 音频类
        AUDIO_MIME_TYPES.add("audio/mpeg");

        // 压缩包类
        ARCHIVE_MIME_TYPES.add("application/zip");
        ARCHIVE_MIME_TYPES.add("application/x-zip-compressed");

        // 汇总所有已分类的MIME（用于查other类型）
        ALL_CATEGORIZED_MIMES.addAll(DOCUMENT_MIME_TYPES);
        ALL_CATEGORIZED_MIMES.addAll(IMAGE_MIME_TYPES);
        ALL_CATEGORIZED_MIMES.addAll(VIDEO_MIME_TYPES);
        ALL_CATEGORIZED_MIMES.addAll(AUDIO_MIME_TYPES);
        ALL_CATEGORIZED_MIMES.addAll(ARCHIVE_MIME_TYPES);
    }

    /**
     * 根据MIME类型获取对应的分类
     * @param mimeType 文件的MIME类型（如application/pdf）
     * @return 分类名称（document/image/video/audio/archive/other）
     */
    public static String getCategoryByMimeType(String mimeType) {
        if (mimeType == null) {
            return "other";
        }
        if (DOCUMENT_MIME_TYPES.contains(mimeType)) {
            return "document";
        } else if (IMAGE_MIME_TYPES.contains(mimeType)) {
            return "image";
        } else if (VIDEO_MIME_TYPES.contains(mimeType)) {
            return "video";
        } else if (AUDIO_MIME_TYPES.contains(mimeType)) {
            return "audio";
        } else if (ARCHIVE_MIME_TYPES.contains(mimeType)) {
            return "archive";
        } else {
            // 其他类型（如application/octet-stream、application/x-msdownload等）
            return "other";
        }
    }

    /**
     * 获取指定分类对应的所有MIME类型集合（用于JPA批量查询）
     * @param category 分类名称（如document）
     * @return 对应的MIME类型集合
     */
    public static Set<String> getMimeTypesByCategory(String category) {
        return switch (category.toLowerCase()) {
            case "document" -> DOCUMENT_MIME_TYPES;
            case "image" -> IMAGE_MIME_TYPES;
            case "video" -> VIDEO_MIME_TYPES;
            case "audio" -> AUDIO_MIME_TYPES;
            case "archive" -> ARCHIVE_MIME_TYPES;
            default -> new HashSet<>();
        };
    }

    public static Set<String> getAllCategorizedMimes() {
        return ALL_CATEGORIZED_MIMES;
    }
}