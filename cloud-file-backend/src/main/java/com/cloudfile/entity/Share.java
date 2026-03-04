package com.cloudfile.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.*;
import jakarta.persistence.Table;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "shares")
public class Share {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "share_code", nullable = false, unique = true, length = 64)
    private String shareCode;

    @Column(name = "share_type", nullable = false)
    private String shareType; // file / folder

    @Column(name = "resource_id")
    private Long resourceId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "share_name", nullable = false)
    private String shareName;

    @Column(name = "share_size")
    private Long shareSize;

    @Column(name = "file_count")
    private Integer fileCount;

    @Column(name = "folder_count")
    private Integer folderCount;

    @Column(name = "expire_time")
    private LocalDateTime expireTime;

    @Column(name = "access_password", length = 64)
    private String accessPassword;

    @Column(name = "allow_save")
    private Boolean allowSave = true;

    @Column(name = "allow_download")
    private Boolean allowDownload = true;

    @Column(name = "view_count")
    private Integer viewCount = 0;

    @Column(name = "save_count")
    private Integer saveCount = 0;

    @Column(name = "download_count")
    private Integer downloadCount = 0;

    @Column(name = "is_cancelled")
    private Boolean isCancelled = false;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
