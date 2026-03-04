package com.cloudfile.controller;

import com.cloudfile.entity.FileInfo;
import com.cloudfile.entity.Folder;
import com.cloudfile.entity.User;
import com.cloudfile.repository.FolderRepository;
import com.cloudfile.service.FolderService;
import com.cloudfile.service.FileService;
import com.cloudfile.dto.request.FolderCreateRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/folders")
@CrossOrigin(origins = "*")
@Slf4j
public class FolderController {

    @Autowired
    private FolderService folderService;



    @PostMapping("/upload-folder")
    public ResponseEntity<?> uploadWithFolder(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "relativePath", required = false) String relativePath,
            @RequestParam(value = "folderId", required = false) Long folderId,
            Authentication authentication
    ) {
        try {
            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);

            Map<String, Object> result = fileService.uploadFileWithPath(
                    file, relativePath, user, folderId
            );

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("文件夹上传失败", e);
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }
    @Autowired
    private FileService fileService;
    @Autowired
    private FolderRepository folderRepository;

    // 创建文件夹
    @PostMapping("/create")
    public ResponseEntity<?> createFolder(
            @RequestBody FolderCreateRequest request,
            Authentication authentication) {
        try {
            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);

            Folder folder = folderService.createFolder(
                    request.getFolderName(),
                    user,
                    request.getParentId()
            );

            return ResponseEntity.ok(folder);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // 获取文件夹列表
    @GetMapping("/list")
    public ResponseEntity<?> getFolders(
            @RequestParam(required = false) Long parentId,
            Authentication authentication) {
        try {
            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);

            List<Folder> folders = folderService.getSubFolders(user, parentId);

            return ResponseEntity.ok(folders);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // 重命名文件夹
    @PutMapping("/{folderId}/rename")
    public ResponseEntity<?> renameFolder(
            @PathVariable Long folderId,
            @RequestParam String newName,
            @RequestParam(required = false) Long parentId,
            Authentication authentication) {
        try {
            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);

            Boolean flag = folderService.renameFolder(parentId, folderId, newName, user);

            return ResponseEntity.ok(flag);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }


    // 移动文件夹到文件夹
    @PutMapping("/{folderId}/moveTo/{targetFolderId}")
    public ResponseEntity<?> moveFolder(
            @PathVariable Long folderId,
            @PathVariable Long targetFolderId,
            Authentication authentication
    ){
        try {
            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);
            Folder folder = folderService.moveFolder(folderId, targetFolderId, user);
            return ResponseEntity.ok(folder);

        }catch (Exception e){
            e.printStackTrace();
            System.out.println("移动文件夹失败");
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "文件夹移动失败"));
        }
    }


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