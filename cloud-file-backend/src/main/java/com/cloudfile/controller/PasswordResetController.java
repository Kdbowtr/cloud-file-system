package com.cloudfile.controller;

import com.cloudfile.service.UserService;
import com.cloudfile.dto.request.PasswordResetRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/password-reset")
@CrossOrigin(origins = "*")
public class PasswordResetController {

    @Autowired
    private UserService userService;

    // 发起密码重置
    @PostMapping("/initiate")
    public ResponseEntity<?> initiateReset(@RequestBody PasswordResetRequest request) {
        try {
            userService.initiatePasswordReset(request.getEmail());

            return ResponseEntity.ok(Map.of(
                    "message", "密码重置邮件已发送，请检查您的邮箱"
            ));
        } catch (Exception e) {
            // 为了安全，即使邮箱不存在也返回成功
            return ResponseEntity.ok(Map.of(
                    "message", "如果该邮箱已注册，您将收到密码重置邮件"
            ));
        }
    }

    // 重置密码
    @PostMapping("/reset")
    public ResponseEntity<?> resetPassword(@RequestBody PasswordResetRequest request) {
        try {
            userService.resetPassword(request.getToken(), request.getNewPassword());

            return ResponseEntity.ok(Map.of("message", "密码重置成功"));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }
}