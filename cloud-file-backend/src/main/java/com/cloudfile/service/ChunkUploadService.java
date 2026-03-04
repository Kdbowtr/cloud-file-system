package com.cloudfile.service;

import com.cloudfile.dto.response.FileUploadResponse;
import com.cloudfile.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.io.*;
import java.nio.file.*;
import java.util.*;

@Service
public class ChunkUploadService {

    @Value("${file.chunk-dir}")
    private String chunkDir;

    @Autowired
    private FileService fileService;

    // 上传分片
    public void uploadChunk(MultipartFile chunk, String fileMd5, Integer chunkNumber) throws IOException {
        Path chunkPath = Paths.get(chunkDir, fileMd5);
        if (!Files.exists(chunkPath)) {
            Files.createDirectories(chunkPath);
        }

        Path chunkFile = chunkPath.resolve(chunkNumber.toString());
        Files.copy(chunk.getInputStream(), chunkFile, StandardCopyOption.REPLACE_EXISTING);
    }

    // 合并分片
    public FileUploadResponse mergeChunks(
            String fileMd5,
            Integer totalChunks,
            String fileName,
            String fileType,
            Long fileSize,
            User user,
            Long folderId
    ) throws Exception {
        Path chunkPath = Paths.get(chunkDir, fileMd5);
        if (!Files.exists(chunkPath)) {
            throw new RuntimeException("分片目录不存在");
        }

        for (int i = 0; i < totalChunks; i++) {
            Path chunkFile = chunkPath.resolve(String.valueOf(i));
            if (!Files.exists(chunkFile)) {
                throw new RuntimeException("缺少分片: " + i);
            }
        }

        Path mergedFile = Paths.get(chunkDir, fileMd5 + "_" + System.currentTimeMillis() + ".tmp");

        try (FileOutputStream fos = new FileOutputStream(mergedFile.toFile())) {
            for (int i = 0; i < totalChunks; i++) {
                Path chunkFile = chunkPath.resolve(String.valueOf(i));
                Files.copy(chunkFile, fos);
            }
        }

        if (fileSize != null && Files.size(mergedFile) != fileSize) {
            Files.deleteIfExists(mergedFile);
            throw new RuntimeException("合并后文件大小校验失败");
        }

        try {
            FileUploadResponse response = fileService.saveChunkMergedFile(
                    fileName,
                    fileMd5,
                    fileType,
                    fileSize,
                    mergedFile,
                    user,
                    folderId
            );
            deleteDirectory(chunkPath.toFile());
            return response;
        } finally {
            Files.deleteIfExists(mergedFile);
        }
    }

    // 检查分片是否已上传
    public Set<Integer> checkUploadedChunks(String fileMd5) {
        Set<Integer> uploadedChunks = new HashSet<>();
        Path chunkPath = Paths.get(chunkDir, fileMd5);

        if (Files.exists(chunkPath)) {
            File[] chunks = chunkPath.toFile().listFiles();
            if (chunks != null) {
                for (File chunk : chunks) {
                    try {
                        uploadedChunks.add(Integer.parseInt(chunk.getName()));
                    } catch (NumberFormatException ignored) {}
                }
            }
        }

        return uploadedChunks;
    }

    private void deleteDirectory(File directory) {
        File[] files = directory.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isDirectory()) {
                    deleteDirectory(file);
                } else {
                    file.delete();
                }
            }
        }
        directory.delete();
    }
}
