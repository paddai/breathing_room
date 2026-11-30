package com.breathingroom.backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** One line in the security log: who did what, from where, and when. Never holds passwords, codes, tokens or keys. */
@Entity
@Table(name = "security_event")
public class SecurityEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false, length = 40)
    private String type;

    private Long userId;

    @Column(length = 254)
    private String email;

    @Column(length = 64)
    private String ip;

    @Column(length = 200)
    private String detail;

    public SecurityEvent() {}

    public Long getId() { return id; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getIp() { return ip; }
    public void setIp(String ip) { this.ip = ip; }
    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }
}
