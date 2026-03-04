package com.cloudfile.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.EqualsAndHashCode; // 新增，优化equals/hashCode

import java.time.LocalDateTime;

@Entity
@Table(name = "folders")
@Data // 替代所有手写的getter/setter、equals、hashCode、toString
@Builder // 建造者模式，方便创建实例
@NoArgsConstructor // 必须保留！JPA反射实例化必须有无参构造器
@AllArgsConstructor // 全参构造器（可选，方便测试/批量赋值）
@EqualsAndHashCode(of = "id") // 关键优化：仅基于主键id生成equals/hashCode
public class Folder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String folderName;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private User owner;

    @ManyToOne
    @JoinColumn(name = "parent_id")
    private Folder parent;

    private Boolean isDeleted = false;
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime deletedAt = null;
    @Column(name = "delete_root_folder_id")
    private Long deleteRootFolderId;

    // 原来手写的所有getter/setter都被@Data替代，无需保留
}