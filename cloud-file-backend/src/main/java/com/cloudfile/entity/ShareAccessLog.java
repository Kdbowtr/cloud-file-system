package com.cloudfile.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "share_access_logs")
public class ShareAccessLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "share_id", nullable = false)
    private Long shareId;

    @Column(name = "visitor_user_id")
    private Long visitorUserId;

    @Column(name = "visitor_ip", length = 64)
    private String visitorIp;

    @Column(name = "action_type", nullable = false)
    private String actionType; // view / download / save

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}