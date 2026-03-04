package com.cloudfile.controller;

import com.cloudfile.dto.response.FileUploadResponse;
import com.cloudfile.entity.User;
import com.cloudfile.service.FileService;
import com.cloudfile.service.ChunkUploadService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.core.Authentication;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/files/chunks")
@CrossOrigin(origins = "*")
public class ChunkUploadController {

    @Autowired
    private ChunkUploadService chunkUploadService;

    @Autowired
    private FileService fileService;

    // 上传分片
    @PostMapping("/upload")
    public ResponseEntity<?> uploadChunk(
            @RequestParam("chunk") MultipartFile chunk,
            @RequestParam("fileMd5") String fileMd5,
            @RequestParam("chunkNumber") Integer chunkNumber) {
        try {
            chunkUploadService.uploadChunk(chunk, fileMd5, chunkNumber);
            return ResponseEntity.ok(Map.of("message", "分片上传成功", "chunkNumber", chunkNumber));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // 检查已上传的分片
    @GetMapping("/check/{fileMd5}")
    public ResponseEntity<?> checkUploadedChunks(@PathVariable String fileMd5) {
        Set<Integer> uploadedChunks = chunkUploadService.checkUploadedChunks(fileMd5);
        return ResponseEntity.ok(Map.of("uploadedChunks", uploadedChunks));
    }

    // 合并分片
    @PostMapping("/merge")
    public ResponseEntity<?> mergeChunks(
            @RequestParam("fileMd5") String fileMd5,
            @RequestParam("totalChunks") Integer totalChunks,
            @RequestParam("fileName") String fileName,
            @RequestParam(value = "fileType", required = false) String fileType,
            @RequestParam(value = "fileSize", required = false) Long fileSize,
            @RequestParam(value = "folderId", required = false) Long folderId,
            Authentication authentication) {
        try {
            String username = authentication.getName();
            User user = fileService.getUserByUsername(username);
            FileUploadResponse response = chunkUploadService.mergeChunks(
                    fileMd5,
                    totalChunks,
                    fileName,
                    fileType,
                    fileSize,
                    user,
                    folderId
            );
            return ResponseEntity.ok(Map.of("message", "文件合并成功", "file", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
