package com.cloudfile.dto.response;
import lombok.Data;

@Data
public class LoginResponseVO {
    private String token;       // JWT token
    private String type = "Bearer"; // 固定值
    private String username;    // 用户名/昵称
}