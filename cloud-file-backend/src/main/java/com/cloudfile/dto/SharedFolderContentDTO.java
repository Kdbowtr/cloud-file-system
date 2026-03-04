package com.cloudfile.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class SharedFolderContentDTO {
    private String currentPath;        // 当前路径（面包屑）
    private List<FolderBreadcrumb> breadcrumbs;
    private List<SharedFolderItem> folders;
    private List<SharedFileItem> files;
    @Data
    public static class FolderBreadcrumb {
        private Long folderId;
        private String folderName;
    }

    @Data
    public static class SharedFolderItem {
        private Long id;
        private String folderName;
        private LocalDateTime createdAt;
    }

    @Data
    public static class SharedFileItem {
        private Long id;
        private String fileName;
        private String fileType;
        private Long fileSize;
        private Boolean canPreview;
        private LocalDateTime createdAt;
    }
}

