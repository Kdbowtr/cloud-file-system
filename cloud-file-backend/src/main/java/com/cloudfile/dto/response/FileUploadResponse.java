package com.cloudfile.dto.response;

public class FileUploadResponse {
    private Long fileId;
    private String fileName;
    private Long fileSize;
    private String message;

    public FileUploadResponse(Long fileId, String fileName, Long fileSize, String message) {
        this.fileId = fileId;
        this.fileName = fileName;
        this.fileSize = fileSize;
        this.message = message;
    }

    public Long getFileId() { return fileId; }
    public String getFileName() { return fileName; }
    public Long getFileSize() { return fileSize; }
    public String getMessage() { return message; }
}