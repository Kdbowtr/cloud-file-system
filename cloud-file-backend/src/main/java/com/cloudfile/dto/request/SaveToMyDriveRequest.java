package com.cloudfile.dto.request;

import lombok.Data;

@Data
public class SaveToMyDriveRequest {
    private Long sourceFolderId;      // 要保存的源文件夹ID（分享中的）
    private Long targetFolderId;      // 目标文件夹ID（我的网盘中的）
}