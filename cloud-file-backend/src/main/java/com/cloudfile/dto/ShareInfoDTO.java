package com.cloudfile.dto;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class ShareInfoDTO {
    private Long id;
    private String shareCode;
    private String shareType;          // file / folder
    private Long resourceId;
    private String shareName;
    private String ownerName;
    private Long shareSize;
    private Integer fileCount;
    private Integer folderCount;
    private LocalDateTime expireTime;
    private Boolean isExpired;
    private Boolean hasPassword;
    private Boolean passwordCorrect;   // 密码是否正确（已验证）
    private Boolean allowSave;
    private Boolean allowDownload;

    private Integer viewCount;
    private Integer saveCount;
    private Integer downloadCount;
    private LocalDateTime createdAt;
}