package com.cloudfile.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Entity
@Table(name = "files")
@Data // 自动生成所有getter/setter、equals、hashCode、toString
@Builder // 建造者模式，方便创建实例
@NoArgsConstructor // JPA必须的无参构造器（核心）
@AllArgsConstructor // 全参构造器（可选，方便测试/批量赋值）
@EqualsAndHashCode(of = "id") // 仅基于主键id生成equals/hashCode，避免关联对象问题
public class FileInfo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String fileName; // 原始文件名

    @Column(nullable = false)
    private String storedName; // 存储文件名(UUID)

    private String fileType; // 文件类型
    private Long fileSize; // 文件大小(字节)
    private String filePath; // 文件存储路径
    private String md5; // 文件MD5值，用于秒传

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private User owner; // 文件所有者

    @ManyToOne
    @JoinColumn(name = "folder_id")
    private Folder folder; // 所属文件夹

    private Boolean isShared = false; // 是否共享
    private String shareCode; // 分享码
    private LocalDateTime shareExpireTime; // 分享过期时间

    private Boolean isDeleted = false; // 是否删除
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    private LocalDateTime accessedAt = null;
    private LocalDateTime deletedAt = null;
    @Column(name = "delete_root_folder_id")
    private Long deleteRootFolderId;

}