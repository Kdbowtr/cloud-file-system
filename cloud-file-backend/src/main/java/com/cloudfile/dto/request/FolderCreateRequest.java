package com.cloudfile.dto.request;

public class FolderCreateRequest {
    private String folderName;
    private Long parentId;

    public String getFolderName() { return folderName; }
    public void setFolderName(String folderName) { this.folderName = folderName; }
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
}