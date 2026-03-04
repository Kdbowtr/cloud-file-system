package com.cloudfile.dto.response;

import com.cloudfile.dto.request.BatchShareRequest;
import lombok.Data;
import java.util.List;

@Data
public class BatchShareResponse {
    private BatchShareRequest.ShareMode mode;
    private SingleShareResult singleShare;      // 单个分享结果
    private List<MultipleShareResult> multipleShares;  // 多个分享结果

    @Data
    public static class SingleShareResult {
        private String shareCode;
        private String shareUrl;
        private String shareName;
        private Integer totalFiles;
        private Integer totalFolders;
        private Long totalSize;
    }

    @Data
    public static class MultipleShareResult {
        private String itemName;
        private String itemType;  // file / folder
        private String shareCode;
        private String shareUrl;
    }


}