package com.cloudfile.controller;

import com.cloudfile.entity.User;
import com.cloudfile.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import java.util.HashMap;

@RestController
@RequestMapping("/api/user")
@CrossOrigin(origins = "*")
public class UserController {

    @Autowired
    private UserService userService;

    // 获取用户信息
    @GetMapping("/info")
    public ResponseEntity<?> getUserInfo(Authentication authentication) {
        try {
            String username = getUsernameFromAuth(authentication);
            User user = userService.getUserInfo(username);

            Map<String, Object> response = new HashMap<>();
            response.put("id", user.getId());
            response.put("username", user.getUsername());
            response.put("email", user.getEmail());
            response.put("isVip", user.getIsVip());
            response.put("vipExpireAt",user.getVipExpireAt());
            response.put("storageUsed", user.getStorageUsed());
            response.put("storageLimit", user.getStorageLimit());
            response.put("createdAt", user.getCreatedAt());

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // 更新用户名
    @PutMapping("/username")
    public ResponseEntity<?> updateUsername(
            @RequestBody Map<String, String> request,
            Authentication authentication) {
        try {
            String currentUsername = getUsernameFromAuth(authentication);
            String newUsername = request.get("newUsername");

            User user = userService.updateUsername(currentUsername, newUsername);

            return ResponseEntity.ok(Map.of(
                    "message", "用户名更新成功",
                    "username", user.getUsername()
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // 更新邮箱
    @PutMapping("/email")
    public ResponseEntity<?> updateEmail(
            @RequestBody Map<String, String> request,
            Authentication authentication) {
        try {
            String username = getUsernameFromAuth(authentication);
            String newEmail = request.get("newEmail");

            User user = userService.updateEmail(username, newEmail);

            return ResponseEntity.ok(Map.of(
                    "message", "邮箱更新成功",
                    "email", user.getEmail()
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // 修改密码
    @PutMapping("/password")
    public ResponseEntity<?> changePassword(
            @RequestBody Map<String, String> request,
            Authentication authentication) {
        try {
            String username = getUsernameFromAuth(authentication);
            String oldPassword = request.get("oldPassword");
            String newPassword = request.get("newPassword");

            userService.changePassword(username, oldPassword, newPassword);

            return ResponseEntity.ok(Map.of("message", "密码修改成功"));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    private String getUsernameFromAuth(Authentication auth) {
        Object principal = auth.getPrincipal();
        if (principal instanceof org.springframework.security.core.userdetails.User) {
            return ((org.springframework.security.core.userdetails.User) principal).getUsername();
        }
        return (String) principal;
    }
}