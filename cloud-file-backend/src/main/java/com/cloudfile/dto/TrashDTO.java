package com.cloudfile.dto;

import com.cloudfile.entity.FileInfo;
import com.cloudfile.entity.Folder;

import java.util.List;

public class TrashDTO {

    private List<Folder> folders;
    private List<FileInfo> files;

    public TrashDTO(List<Folder> folders, List<FileInfo> files) {
        this.folders = folders;
        this.files = files;
    }

    public List<Folder> getFolders() {
        return folders;
    }

    public List<FileInfo> getFiles() {
        return files;
    }
}
