package com.cloudfile.controller;

import com.cloudfile.dto.QualityOption;
import com.cloudfile.entity.FileInfo;
import com.cloudfile.entity.Folder;
import com.cloudfile.entity.User;
import com.cloudfile.repository.FileInfoRepository;
import com.cloudfile.repository.FolderRepository;
import com.cloudfile.service.*;
import com.cloudfile.dto.response.FileUploadResponse;
import com.cloudfile.util.BoundedInputStream;
import com.cloudfile.util.JwtUtil;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

import org.springframework.core.io.ByteArrayResource;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;


@RestController
@RequestMapping("/api/files")
@CrossOrigin(origins = "*")
@Slf4j
public class FileController {

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private UserService userService;

    @Autowired
    private FileService fileService;


    @Autowired
    private FolderService folderService;


    //配置基础URL
    @Value("${server.base-url:http://localhost:8080}")
    private String baseUrl;

    @Autowired
    private FileInfoRepository fileInfoRepository;

    @Autowired
    private FolderRepository folderRepository;

    //获取文件列表
    @GetMapping("/list")
    public ResponseEntity<?> getUserFiles(@RequestParam(required = false) Long folderId
            , Authentication authentication) {
        try {
            System.out.println("========== 获取文件列表 ==========");

            String username = getUsernameFromAuthentication(authentication);
            System.out.println("用户名: " + username);

            // 查询用户
            User user = fileService.getUserByUsername(username);
            if (user == null) {
                System.out.println("❌ 用户不存在: " + username);
                return ResponseEntity.status(404)
                        .body(Map.of("error", "用户不存在"));
            }


            System.out.println("✅ 找到用户: " + user.getUsername());

            // 获取文件列表
            if (folderId == null) {
                return ResponseEntity.ok(fileService.getUserRootFiles(user));
            }
            List<FileInfo> files = fileService.getFolderFiles(user, folderId);
            return ResponseEntity.ok(files);

        } catch (Exception e) {
            System.out.println("❌ 获取文件列表异常: " + e.getMessage());
            e.printStackTrace();
            System.out.println("================================");
            return ResponseEntity.status(500)
                    .body(Map.of("error", "服务器错误: " + e.getMessage()));
        }
    }

    //获取存储空间
    @GetMapping("/storage")
    public ResponseEntity<?> getStorageInfo(Authentication authentication) {
        try {
            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);

            FileService.StorageInfo storageInfo = fileService.getStorageInfo(user);
            HashMap<Object, Object> response = new HashMap<>();
            response.put("total", storageInfo.getTotal());
            response.put("used", storageInfo.getUsed());
            response.put("percent", storageInfo.getPercent());
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }


    // ==================== 按分类获取 ====================
    @GetMapping("/category/{type}")
    public ResponseEntity<?> cateGoryFile(@PathVariable String type, Authentication authentication) {
        try {
            System.out.println("分类id: "+type);

            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);
            System.out.println("用户id: "+user.getId());
            List<FileInfo> files = fileService.getCategoryFile(user,type);

            return ResponseEntity.ok(files);
        }catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    // ==================== 文件上传 ====================
    @PostMapping("/upload")
    public ResponseEntity<?> uploadFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "folderId", required = false) Long folderId,
            Authentication authentication) {
        try {
            System.out.println("========== 文件上传 ==========");
            System.out.println("文件名: " + file.getOriginalFilename());
            System.out.println("文件大小: " + file.getSize());

            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);

            FileUploadResponse response = fileService.uploadFile(file, user, folderId);

            System.out.println("✅ 上传成功");
            System.out.println("============================");

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            System.out.println("❌ 上传失败: " + e.getMessage());
            e.printStackTrace();
            System.out.println("============================");
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ==================== 文件下载 ====================
    @GetMapping("/download/{fileId}")
    public ResponseEntity<Resource> downloadFile(
            @PathVariable Long fileId,
            Authentication authentication) {
        try {
            System.out.println("========== 文件下载 ==========");
            System.out.println("文件ID: " + fileId);

            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);

            File file = fileService.downloadFile(fileId, user);
            Resource resource = new FileSystemResource(file);

            System.out.println("✅ 下载成功");
            System.out.println("============================");

            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"" + file.getName() + "\"")
                    .body(resource);
        } catch (Exception e) {
            System.out.println("❌ 下载失败: " + e.getMessage());
            e.printStackTrace();
            System.out.println("============================");
            return ResponseEntity.badRequest().build();
        }
    }


    // ==================== 重命名文件 ====================
    @PutMapping("/{fileId}/rename")
    public ResponseEntity<?> renameFolder(
            @PathVariable Long fileId,
            @RequestParam String newName,
            @RequestParam(required = false) Long FolderId,
            Authentication authentication) {
        try {
            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);

            Boolean flag = fileService.renameFile(FolderId, fileId, newName, user);

            return ResponseEntity.ok(flag);
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }


    // 移动文件到文件夹
    @PutMapping("/{fileId}/moveTo")
    public ResponseEntity<?> moveFile(
            @PathVariable Long fileId,
            @RequestParam(required = false) Long targetFolderId,
            Authentication authentication) {
        try {
            String username = getUsernameFromAuthentication(authentication);
            User user = userService.getUserInfo(username);

            folderService.moveFileToFolder(fileId, targetFolderId, user);

            return ResponseEntity.ok(Map.of("message", "文件移动成功"));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }


    // ==================== 分享文件 ====================
    @PostMapping("/{fileId}/share")
    public ResponseEntity<?> shareFile(
            @PathVariable Long fileId,
            @RequestParam(value = "expireDays", required = false) Integer expireDays,
            Authentication authentication) {
        try {
            System.out.println("========== 分享文件 ==========");
            System.out.println("文件ID: " + fileId);
            System.out.println("有效期: " + expireDays + " 天");

            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);

            String shareCode = fileService.shareFile(fileId, user, expireDays);
            String shareUrl = String.format("%s/api/files/shared/%s", baseUrl, shareCode);

            System.out.println("✅ 分享成功");
            System.out.println("分享码: " + shareCode);
            System.out.println("============================");

            return ResponseEntity.ok(Map.of(
                    "shareCode", shareCode,
                    "shareUrl", shareUrl
            ));
        } catch (Exception e) {
            System.out.println("❌ 分享失败: " + e.getMessage());
            e.printStackTrace();
            System.out.println("============================");
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // ==================== 获取所有共享文件 ====================
    @GetMapping("/shared/list")
    public ResponseEntity<List<FileInfo>> userShareFile(
            Authentication authentication) {
        try {
            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);
            List<FileInfo> sharedFileList = fileService.getSharedFiles(user);
            return ResponseEntity.ok(sharedFileList);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }

    // 访问分享文件
    @GetMapping("/shared/{shareCode}")
    public ResponseEntity<Resource> downloadSharedFile(@PathVariable String shareCode) {
        try {
            System.out.println("========== 访问分享文件 ==========");
            System.out.println("分享码: " + shareCode);
            FileInfo fileInfo = fileService.getFileByShareCode(shareCode);
            File file = new File(fileInfo.getFilePath());
            if (!file.exists()) {
                throw new RuntimeException("文件不存在");
            }
            FileSystemResource resource = new FileSystemResource(file);

            String filename = URLEncoder.encode(fileInfo.getFileName(), StandardCharsets.UTF_8.toString()).replaceAll("\\+", "%20");
            System.out.println("✅ 分享文件下载成功: " + fileInfo.getFileName());
            System.out.println("================================");

            return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename*=UTF-8''" + filename)
                    .body(resource);
        } catch (Exception e) {
            System.out.println("❌ 访问分享文件失败: " + e.getMessage());
            e.printStackTrace();
            System.out.println("================================");
            return ResponseEntity.badRequest().build();
        }
    }

    // ==================== 最近使用文件 ====================
    @GetMapping("/recent/list")
    public ResponseEntity<List<FileInfo>> recentFile(Authentication authentication){
        try {
            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);
            List<FileInfo> files = fileService.getRecentFile(user);

            return ResponseEntity.ok(files);
        }catch (Exception e){
            return ResponseEntity.badRequest().build();
        }
    }

    // ==================== 搜索文件 ====================
    @GetMapping("/search")
    public ResponseEntity<?> searchFiles(
            @RequestParam String keyword,
            @RequestParam(required = false) Long folderId,
            Authentication authentication) {
        try {

            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);

            List<FileInfo> files = fileService.searchFiles(keyword, user, folderId);
            List<Folder> folders = folderService.searchFolders(keyword, user, folderId);

            return ResponseEntity.ok(Map.of(
                    "files", files,
                    "folders", folders
            ));
        } catch (Exception e) {
            System.out.println("❌ 搜索失败: " + e.getMessage());
            e.printStackTrace();
            System.out.println("============================");
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    @Autowired
    private FilePreviewService previewService;

    @GetMapping("/preview/image/{fileId}/icon")
    public ResponseEntity<byte[]> IconImage(
            @PathVariable Long fileId,
            @RequestParam(required = false, defaultValue = "480") int w,
            Authentication authentication
    ) throws IOException {

        String username = getUsernameFromAuthentication(authentication);
        User user = userService.getUserInfo(username);
        File file = fileService.downloadFile(fileId, user);

        BufferedImage src = ImageIO.read(file);

        int targetWidth = Math.min(w, src.getWidth());
        int targetHeight = src.getHeight() * targetWidth / src.getWidth();

        Image scaled = src.getScaledInstance(targetWidth, targetHeight, Image.SCALE_SMOOTH);
        BufferedImage output = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);

        Graphics2D g = output.createGraphics();
        g.drawImage(scaled, 0, 0, null);
        g.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(output, "jpg", out);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .body(out.toByteArray());
    }
    // 图片预览
    @GetMapping("/preview/image/{fileId}")
    public ResponseEntity<byte[]> previewImage(
            @PathVariable Long fileId,
            @RequestParam(required = false, defaultValue = "1080") int w,
            Authentication authentication
    ) throws IOException {

        String username = getUsernameFromAuthentication(authentication);
        User user = userService.getUserInfo(username);
        File file = fileService.downloadFile(fileId, user);

        BufferedImage src = ImageIO.read(file);

        int targetWidth = Math.min(w, src.getWidth());
        int targetHeight = src.getHeight() * targetWidth / src.getWidth();

        Image scaled = src.getScaledInstance(targetWidth, targetHeight, Image.SCALE_SMOOTH);
        BufferedImage output = new BufferedImage(
                targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);

        Graphics2D g = output.createGraphics();
        g.drawImage(scaled, 0, 0, null);
        g.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(output, "jpg", out);
        fileService.setAccessAt(fileId,user);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .body(out.toByteArray());
    }
    // 类成员变量：
// key = "fileId:username"，value = File 对象，缓存 30 秒
    private final Cache<String, File> mediaFileCache = Caffeine.newBuilder()
            .expireAfterWrite(30, TimeUnit.SECONDS)
            .maximumSize(200)
            .build();

    /**
     * 获取媒体流（支持清晰度和 Range 请求）
     */

    @GetMapping("/preview/media/{fileId}")
    public ResponseEntity<Resource> streamMedia(
            @PathVariable Long fileId,
            @RequestParam(value = "quality", required = false, defaultValue = "original") String quality,
            @RequestParam(value = "token", required = false) String tokenParam,
            @RequestHeader(value = "Range", required = false) String range,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            Authentication authentication
    ) throws IOException {
        // ---------- 认证 ----------
        String username;
        try {
            if (authentication != null && authentication.isAuthenticated()) {
                username = getUsernameFromAuthentication(authentication);
            } else if (tokenParam != null && !tokenParam.isEmpty()) {
                username = getUsernameFromToken(tokenParam);
            } else if (authHeader != null && authHeader.startsWith("Bearer ")) {
                username = getUsernameFromToken(authHeader.substring(7));
            } else {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
            }
        } catch (Exception e) {
            log.warn("认证失败: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        // ---------- 获取文件（带缓存，减少 DB 查询） ----------
        File file;
        try {
            String cacheKey = fileId + ":" + username + ":" + quality;
            file = mediaFileCache.get(cacheKey, k -> {
                try {
                    User user = userService.getUserInfo(username);
                    return fileService.getMediaFile(fileId, quality, user);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
        } catch (Exception e) {
            log.error("获取媒体文件失败 fileId={}: {}", fileId, e.getMessage());
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        if (file == null || !file.exists()) {
            return ResponseEntity.notFound().build();
        }

        // ---------- 解析 Range ----------
        long fileSize = file.length();
        long start = 0;
        long end = fileSize - 1;
        boolean isRangeRequest = false;

        if (range != null && range.startsWith("bytes=")) {
            isRangeRequest = true;
            String[] parts = range.substring(6).split("-");
            start = Long.parseLong(parts[0]);
            if (parts.length > 1 && !parts[1].isEmpty()) {
                end = Long.parseLong(parts[1]);
            }
            // 防止非法范围导致资源泄漏
            start = Math.max(0, Math.min(start, fileSize - 1));
            end   = Math.max(start, Math.min(end, fileSize - 1));
        }

        long contentLength = end - start + 1;

        // ---------- 构造响应流（关键：用 BoundedInputStream 限制读取长度） ----------
        // BoundedInputStream 读满 contentLength 字节后自动 EOF，
        // Spring 的 InputStreamResource 收到 EOF 后会关闭流，
        // 从而让 Tomcat 线程和 Socket 尽快释放，不再阻塞连接池。
        FileInputStream rawStream;
        try {
            rawStream = new FileInputStream(file);
            if (start > 0) {
                rawStream.skip(start);
            }
        } catch (IOException e) {
            log.error("打开媒体文件失败: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }

        // BoundedInputStream：读到 contentLength 后自动停止，不需要客户端主动断开
        InputStream boundedStream = new BoundedInputStream(rawStream, contentLength);

        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + fileSize);
        headers.set(HttpHeaders.ACCEPT_RANGES, "bytes");
        headers.setContentLength(contentLength);
        headers.setContentType(
                MediaTypeFactory.getMediaType(file.getName())
                        .orElse(MediaType.APPLICATION_OCTET_STREAM)
        );
        headers.setCacheControl(CacheControl.maxAge(1, TimeUnit.HOURS));

        // ---------- 异步记录访问时间（不阻塞请求，不占用 DB 连接） ----------
        // 只在非 Range 请求或首次请求时记录，避免每次 seek 都写库
        if (!isRangeRequest || start == 0) {
            final String finalUsername = username;
            CompletableFuture.runAsync(() -> {
                try {
                    User user = userService.getUserInfo(finalUsername);
                    fileService.setAccessAt(fileId, user);
                } catch (Exception e) {
                    log.warn("异步更新 accessAt 失败 fileId={}: {}", fileId, e.getMessage());
                }
            });
        }

        return new ResponseEntity<>(
                new InputStreamResource(boundedStream),
                headers,
                isRangeRequest ? HttpStatus.PARTIAL_CONTENT : HttpStatus.OK
        );
    }

    private String getUsernameFromToken(String token) {
        // 这里需要使用你的 JwtUtil 来解析 token
        // 假设你有一个 JwtUtil 类
        return jwtUtil.getUsernameFromToken(token);
    }
    /**
     * 获取可用清晰度列表
     */
    @GetMapping("/media/{fileId}/qualities")
    public ResponseEntity<List<QualityOption>> getAvailableQualities(
            @PathVariable Long fileId,
            Authentication authentication
    ) {
        String username = getUsernameFromAuthentication(authentication);
        User user = userService.getUserInfo(username);

        List<QualityOption> qualities = fileService.getAvailableQualities(fileId, user);
        return ResponseEntity.ok(qualities);
    }


    // 预览文件
    @GetMapping("/preview/{fileId}")
    public ResponseEntity<?> previewFile(@PathVariable Long fileId, Authentication authentication) {
        try {
            String username = getUsernameFromAuthentication(authentication);
            User user = userService.getUserInfo(username);
            File file = fileService.downloadFile(fileId, user);

            // 检查是否支持预览
            if (!previewService.isSupportPreview(file.getName())) {
                return ResponseEntity.ok()
                        .body(Map.of("error", "该文件类型不支持预览", "supportPreview", false));
            }

            // 获取准确的 Content-Type
            String contentType = previewService.getContentType(file.getName());
            System.out.println(contentType);

            // 读取文件内容...
            byte[] data = Files.readAllBytes(file.toPath());

            fileService.setAccessAt(fileId,user);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .body(new ByteArrayResource(data));

        } catch (Exception e) {
            System.out.println("预览加载失败：");
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    // 列出压缩文件内容
    @PostMapping("/archive/{fileId}/list")
    public ResponseEntity<?> listArchiveContents(
            @PathVariable Long fileId,
            Authentication authentication) {
        try {
            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);
            File file = fileService.downloadFile(fileId, user);
            if (!previewService.getFileType(file.getName()).equals("archive")) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "不是压缩文件"));
            }

            List<String> contents = previewService.listZipContents(file);
            // 获取目标文件夹
            fileService.setAccessAt(fileId,user);
            return ResponseEntity.ok(Map.of(
                    "fileName", file.getName(),
                    "contents", contents
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }



    // 解压文件
    @PostMapping("/archive/{fileId}/extract")
    public ResponseEntity<?> extractArchive(
            @PathVariable Long fileId,
            @RequestParam(required = false) Long targetFolderId,
            Authentication authentication) {
        try {
            String username = getUsernameFromAuthentication(authentication);
            User user = fileService.getUserByUsername(username);
            FileInfo fileInfo = fileService.getFileByIdAndOwner(fileId,user); // 需要这个方法

            String originalFileName = fileInfo.getFileName(); // 原始文件名，比如 "test.zip"

            File file = fileService.downloadFile(fileId, user);

            if (!previewService.getFileType(file.getName()).equals("archive")) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "不是压缩文件"));
            }

            // 获取目标文件夹
            Folder targetFolder = null;
            if (targetFolderId != null) {
                targetFolder = folderRepository.findById(targetFolderId).orElse(null);
            }

            // 解压并保存到数据库
            previewService.extractZipAndSave(file, originalFileName, user, targetFolder);

            return ResponseEntity.ok(Map.of(
                    "message", "解压成功，文件已添加到文件列表"
            ));
        } catch (Exception e) {
            System.out.println("❌ 解压失败: " + e.getMessage());
            e.printStackTrace();
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "解压失败: " + e.getMessage()));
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