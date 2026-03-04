package com.cloudfile.controller;

import com.cloudfile.dto.TrashDTO;
import com.cloudfile.entity.User;
import com.cloudfile.service.FileService;
import com.cloudfile.service.FolderService;
import com.cloudfile.service.TrashService;
import com.cloudfile.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/trash")
@CrossOrigin(origins = "*")
public class TrashController {
    @Autowired
    private TrashService trashService;

    @Autowired
    private UserService userService;

    @Autowired
    private FileService fileService;

    @Autowired
    private FolderService folderService;

    // ==================== 清空回收站 ====================
    @DeleteMapping("/clear")
    public ResponseEntity<?> allClear(Authentication authentication) {
        String username = getUsernameFromAuthentication(authentication);
        // 查询用户
        User user = userService.getUserInfo(username);
        trashService.clearTrash(user);
        return ResponseEntity.ok(true);
    }


    // ==================== true删除文件 ====================
    @DeleteMapping("/file/{fileId}/hard")
    public ResponseEntity<?> deleteFiles(
            @PathVariable Long fileId,
            Authentication authentication) {
        try {
            String username = getUsernameFromAuthentication(authentication);
            // 查询用户
            User user = userService.getUserInfo(username);
            fileService.deleteSingleFile(fileId,user);

            return ResponseEntity.ok(true);
        } catch (Exception e) {
            System.out.println("❌ 删除异常: " + e.getMessage());
            System.out.println("================================");
            return ResponseEntity.status(500)
                    .body(Map.of("error", "服务器错误: " + e.getMessage()));
        }
    }


    // ==================== true删除文件夹 ====================
    @DeleteMapping("/folder/{folderId}/hard")
    public ResponseEntity<?> deleteFolders(
            @PathVariable Long folderId,
            Authentication authentication) {
        try {
            String username = getUsernameFromAuthentication(authentication);
            // 查询用户
            User user = userService.getUserInfo(username);
            folderService.deleteFolderCompletely(folderId,user);

            return ResponseEntity.ok(true);
        } catch (Exception e) {
            System.out.println("❌ 删除文件夹异常: " + e.getMessage());
            System.out.println("================================");
            return ResponseEntity.status(500)
                    .body(Map.of("error", "服务器错误: " + e.getMessage()));
        }
    }


    // ==================== 软删除文件夹 ====================
    @PutMapping("/folder/{folderId}/toTrash")
    public ResponseEntity<?> folderToTrash(
            @PathVariable Long folderId,
            Authentication authentication
    ){
        String username = getUsernameFromAuthentication(authentication);
        User user = userService.getUserInfo(username);
        trashService.softDeleteFolder(folderId,user);
        return ResponseEntity.ok(true);
    }

    // ==================== 软删除文件 ====================
    @PutMapping("/file/{fileId}/toTrash")
    public ResponseEntity<?> fileToTrash(
            @PathVariable Long fileId,
            Authentication authentication
    ){
        String username = getUsernameFromAuthentication(authentication);
        User user = userService.getUserInfo(username);
        trashService.softDeleteFile(fileId,user);
        return ResponseEntity.ok(true);
    }

    // ==================== 获取文件和文件夹列表 ====================
    @GetMapping("/list")
    public ResponseEntity<?> allList(Authentication authentication) {
        String username = getUsernameFromAuthentication(authentication);
        User user = userService.getUserInfo(username);
        try {
            TrashDTO trashDTO = trashService.getTrash(user.getId());
            return ResponseEntity.ok(trashDTO);
        }catch (Exception e){
            e.printStackTrace();
            return ResponseEntity.status(500).build();
        }
    }

    // ==================== 恢复文件 ====================
    @PutMapping("/file/{fileId}/restore")
    public ResponseEntity<?> restoreFile(
            @PathVariable Long fileId,
            Authentication authentication
    ){
        String username = getUsernameFromAuthentication(authentication);
        User user = userService.getUserInfo(username);
        try {
            trashService.restoreFile(fileId,user);
            return ResponseEntity.ok(true);
        }catch (Exception e){
            e.printStackTrace();
            return ResponseEntity.status(500).build();
        }
    }
    // ==================== 恢复文件夹 ====================
    @PutMapping("/folder/{folderId}/restore")
    public ResponseEntity<?> restoreFolder(
            @PathVariable Long folderId,
            Authentication authentication
    ){
        String username = getUsernameFromAuthentication(authentication);
        User user = userService.getUserInfo(username);
        try {
            trashService.restoreFolder(folderId,user);
            return ResponseEntity.ok(true);
        }catch (Exception e){
            e.printStackTrace();
            return ResponseEntity.status(500).build();
        }
    }
    // ==================== 辅助方法：从 Authentication 获取用户名 ====================
    private String getUsernameFromAuthentication(Authentication authentication) {
        if (authentication == null) {
            throw new RuntimeException("未登录");
        }

        Object principal = authentication.getPrincipal();

        if (principal instanceof org.springframework.security.core.userdetails.User) {
            return ((org.springframework.security.core.userdetails.User) principal).getUsername();
        } else if (principal instanceof String) {
            return (String) principal;
        } else {
            throw new RuntimeException("无法识别的认证信息");
        }
    }
}
