package com.cloudfile.dto.request;

import lombok.Data;

@Data
public class ShareCreateRequest {
    private Integer expireDays;        // 有效期（天），null为永久
    private String password;           // 访问密码（可选）
    private Boolean allowSave = true;  // 允许转存
    private Boolean allowDownload = true; // 允许下载
}