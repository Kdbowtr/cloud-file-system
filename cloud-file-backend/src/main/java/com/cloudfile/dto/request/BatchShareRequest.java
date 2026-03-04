package com.cloudfile.dto.request;

import lombok.Data;
import java.util.List;

@Data
public class BatchShareRequest {
    private List<Long> fileIds;           // 要分享的文件ID列表
    private List<Long> folderIds;         // 要分享的文件夹ID列表
    private Integer expireDays;           // 有效期（天）
    private String password;              // 访问密码
    private Boolean allowSave;            // 允许转存
    private Boolean allowDownload;        // 允许下载
    private ShareMode mode;               // 分享模式

    public enum ShareMode {
        SINGLE,      // 合并为单个分享（创建临时文件夹）
        MULTIPLE     // 创建多个独立分享
    }
}