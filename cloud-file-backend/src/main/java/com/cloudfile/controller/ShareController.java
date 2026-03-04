package com.cloudfile.controller;

import com.cloudfile.dto.BatchShareContentDTO;

import com.cloudfile.dto.ShareInfoDTO;
import com.cloudfile.dto.SharedFolderContentDTO;
import com.cloudfile.dto.request.BatchShareRequest;
import com.cloudfile.dto.request.SaveToMyDriveRequest;
import com.cloudfile.dto.request.ShareCreateRequest;
import com.cloudfile.dto.response.BatchShareResponse;
import com.cloudfile.entity.FileInfo;
import com.cloudfile.entity.User;
import com.cloudfile.service.FileService;
import com.cloudfile.service.ShareService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/shares")
public class ShareController {

    @Autowired
    private ShareService shareService;

    @Autowired
    private FileService fileService;

    @Value("${app.base-url:http://localhost:8081}")
    private String baseUrl;

    // ==================== 创建分享 ====================

    /**
     * 分享文件
     */
    @PostMapping("/file/{fileId}")
    public ResponseEntity<?> shareFile(
            @PathVariable Long fileId,
            @RequestBody ShareCreateRequest request,
            Authentication authentication) {
        try {
            User user = getUserFromAuth(authentication);

            ShareInfoDTO share = shareService.createFileShare(
                    fileId,
                    user.getId(),
                    request.getExpireDays(),
                    request.getPassword(),
                    request.getAllowSave(),
                    request.getAllowDownload()
            );

            String shareUrl = String.format("%s/share/%s", baseUrl, share.getShareCode());

            return ResponseEntity.ok(Map.of(
                    "shareCode", share.getShareCode(),
                    "shareUrl", shareUrl,
                    "expireTime", share.getExpireTime() != null ? share.getExpireTime() : "永久"
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 分享文件夹
     */
    @PostMapping("/folder/{folderId}")
    public ResponseEntity<?> shareFolder(
            @PathVariable Long folderId,
            @RequestBody ShareCreateRequest request,
            Authentication authentication) {
        try {
            User user = getUserFromAuth(authentication);

            ShareInfoDTO share = shareService.createFolderShare(
                    folderId,
                    user.getId(),
                    request.getExpireDays(),
                    request.getPassword(),
                    request.getAllowSave(),
                    request.getAllowDownload()
            );

            String shareUrl = String.format("%s/share/%s", baseUrl, share.getShareCode());

            return ResponseEntity.ok(Map.of(
                    "shareCode", share.getShareCode(),
                    "shareUrl", shareUrl,
                    "expireTime", share.getExpireTime() != null ? share.getExpireTime() : "永久",
                    "fileCount", share.getFileCount(),
                    "folderCount", share.getFolderCount()
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 批量分享文件
     */
    @PostMapping("/batch/files")
    public ResponseEntity<?> batchShareFiles(
            @RequestBody BatchShareRequest request,
            Authentication authentication) {
        try {
            User user = getUserFromAuth(authentication);

            // TODO: 实现批量分享逻辑

            return ResponseEntity.ok(Map.of("success", true));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ==================== 访问分享 ====================

    /**
     * 获取分享信息（不需要登录）
     */
    @GetMapping("/{shareCode}")
    public ResponseEntity<?> getShareInfo(
            @PathVariable String shareCode,
            @RequestParam(required = false) String password,
            HttpServletRequest request) {
        try {
            String visitorIp = getClientIp(request);

            ShareInfoDTO info = shareService.getShareInfo(shareCode, password, visitorIp);

            return ResponseEntity.ok(info);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }
    /**
     * 批量分享文件和文件夹
     */
    @PostMapping("/batch")
    public ResponseEntity<?> batchShare(
            @RequestBody BatchShareRequest request,
            Authentication authentication) {
        try {
            User user = getUserFromAuth(authentication);

            BatchShareResponse response = shareService.batchShare(request, user.getId());

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error(e.getMessage());
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 获取批量分享的内容
     */
    @GetMapping("/{shareCode}/batch")
    public ResponseEntity<?> getBatchShareContent(
            @PathVariable String shareCode,
            @RequestParam(required = false) String password) {
        try {
            BatchShareContentDTO content = shareService.getBatchShareContent(shareCode, password);

            return ResponseEntity.ok(content);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }


    /**
     * 获取 batch 分享内某个子文件夹的内容
     * GET /api/shares/{shareCode}/batch/folder?folderId=xxx&password=xxx
     */
    @GetMapping("/{shareCode}/batch/folder")
    public ResponseEntity<?> getBatchFolderContent(
            @PathVariable String shareCode,
            @RequestParam Long folderId,
            @RequestParam(required = false) String password) {
        try {
            SharedFolderContentDTO content = shareService.getBatchFolderContent(
                    shareCode,
                    folderId,
                    password
            );
            return ResponseEntity.ok(content);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }
    /**
     * 获取分享的文件夹内容
     */
    @GetMapping("/{shareCode}/folder")
    public ResponseEntity<?> getSharedFolderContent(
            @PathVariable String shareCode,
            @RequestParam(required = false) Long folderId,
            @RequestParam(required = false) String password,
            HttpServletRequest request) {
        try {
            String visitorIp = getClientIp(request);

            SharedFolderContentDTO content = shareService.getSharedFolderContent(
                    shareCode,
                    folderId,
                    password,
                    visitorIp
            );

            return ResponseEntity.ok(content);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ==================== 下载 ====================

    /**
     * 下载分享的文件
     */
    @GetMapping("/{shareCode}/download/file/{fileId}")
    public ResponseEntity<Resource> downloadSharedFile(
            @PathVariable String shareCode,
            @PathVariable Long fileId,
            @RequestParam(required = false) String password,
            HttpServletRequest request) {
        try {
            String visitorIp = getClientIp(request);

            // 验证并记录下载
            shareService.validateAndLogDownload(shareCode, fileId, password, visitorIp, null);

            // 实际下载逻辑
            FileInfo fileInfo = fileService.getFileById(fileId);
            File file = fileService.getPhysicalFile(fileInfo);
            Resource resource = new FileSystemResource(file);

            String filename = URLEncoder.encode(fileInfo.getFileName(), StandardCharsets.UTF_8.toString())
                    .replaceAll("\\+", "%20");

            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename*=UTF-8''" + filename)
                    .body(resource);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }

    /**
     * 下载分享的文件夹（打包为ZIP）
     */
    @GetMapping("/{shareCode}/download/folder")
    public ResponseEntity<?> downloadSharedFolder(
            @PathVariable String shareCode,
            @RequestParam(required = false) Long folderId,
            @RequestParam(required = false) String password,
            HttpServletRequest request) {
        try {
            String visitorIp = getClientIp(request);

            // TODO: 实现文件夹打包下载

            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ==================== 转存 ====================

    /**
     * 转存分享的文件到自己的网盘（需要登录）
     */
    @PostMapping("/{shareCode}/save/file/{fileId}")
    public ResponseEntity<?> saveSharedFile(
            @PathVariable String shareCode,
            @PathVariable Long fileId,
            @RequestBody SaveToMyDriveRequest saveRequest,
            @RequestParam(required = false) String password,
            Authentication authentication,
            HttpServletRequest request) {
        try {
            User user = getUserFromAuth(authentication);
            String visitorIp = getClientIp(request);

            shareService.saveFileToMyDrive(
                    shareCode,
                    fileId,
                    user.getId(),
                    saveRequest.getTargetFolderId(),
                    password,
                    visitorIp
            );

            return ResponseEntity.ok(Map.of("success", true, "message", "转存成功"));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 转存分享的文件夹到自己的网盘（需要登录）
     */
    @PostMapping("/{shareCode}/save/folder")
    public ResponseEntity<?> saveSharedFolder(
            @PathVariable String shareCode,
            @RequestBody SaveToMyDriveRequest saveRequest,
            @RequestParam(required = false) String password,
            Authentication authentication,
            HttpServletRequest request) {
        try {
            User user = getUserFromAuth(authentication);
            String visitorIp = getClientIp(request);

            shareService.saveFolderToMyDrive(
                    shareCode,
                    saveRequest.getSourceFolderId(),
                    user.getId(),
                    saveRequest.getTargetFolderId(),
                    password,
                    visitorIp
            );

            return ResponseEntity.ok(Map.of("success", true, "message", "转存成功"));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ==================== 管理分享 ====================

    /**
     * 获取我的分享列表
     */
    @GetMapping("/my")
    public ResponseEntity<?> getMyShares(Authentication authentication) {
        try {
            User user = getUserFromAuth(authentication);

            return ResponseEntity.ok(shareService.getUserShares(user.getId()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 取消分享
     */
    @DeleteMapping("/{shareId}")
    public ResponseEntity<?> cancelShare(
            @PathVariable Long shareId,
            Authentication authentication) {
        try {
            User user = getUserFromAuth(authentication);

            shareService.cancelShare(shareId, user.getId());

            return ResponseEntity.ok(Map.of("success", true));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ==================== 工具方法 ====================

    private User getUserFromAuth(Authentication authentication) {
        String username = authentication.getName();
        return fileService.getUserByUsername(username);
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("X-Real-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        return ip;
    }
}
