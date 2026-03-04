package com.cloudfile.dto;

import lombok.Data;
import java.util.List;

@Data
public class BatchShareContentDTO {
    private List<Item> files;
    private List<Item> folders;

    @Data
    public static class Item {
        private Long id;
        private String name;
        private String type;        // file / folder
        private Long size;
        private String fileType;    // 仅文件
        private Boolean canPreview; // 仅文件
        private Integer fileCount;  // 仅文件夹
        private Integer folderCount; // 仅文件夹
    }
}