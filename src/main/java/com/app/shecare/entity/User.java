package com.app.shecare.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

@Entity
@Table(name = "users",
       uniqueConstraints = {
           @UniqueConstraint(columnNames = "email"),
           @UniqueConstraint(columnNames = "phoneNumber")
       })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String username;

    // Login via Email or Phone
    @Column(nullable = false)
    private String email;

    @Column(nullable = true)
    private String phoneNumber;

    @Column(nullable = true)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(name = "google_id")
    private String googleId;

    @Builder.Default
    @Column(nullable = false)
    private Boolean enabled = true;

    @Builder.Default
    @Column(nullable = false)
    private Boolean emailVerified = false;

    @Builder.Default
    @Column(nullable = false)
    private Boolean phoneVerified = false;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    // Automatically set timestamps and non-null defaults
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (deactivated == null) {
            deactivated = false;
        }
        if (enabled == null) {
            enabled = true;
        }
        if (emailVerified == null) {
            emailVerified = false;
        }
        if (phoneVerified == null) {
            phoneVerified = false;
        }
        if (isPremium == null) {
            isPremium = false;
        }
        if (chatCountToday == null) {
            chatCountToday = 0;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    // One-to-One mapping with Profile
    @OneToOne(mappedBy = "user", cascade = CascadeType.ALL)
    @JsonIgnore
    private Profile profile;

    @Builder.Default
    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<EmergencyContact> emergencyContacts = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "user")
    @JsonIgnore
    private List<DailySymptomLog> symptomLogs = new ArrayList<>();

    // 🔹 Premium Subscription
    @Builder.Default
    @Column(name = "is_premium")
    private Boolean isPremium = false;

    @Column(name = "premium_expiry")
    private LocalDateTime premiumExpiry;

    // 🔹 Chat Limit Tracking
    @Builder.Default
    @Column(name = "chat_count_today")
    private Integer chatCountToday = 0;

    @Column(name = "last_chat_date")
    private LocalDate lastChatDate;

    @Builder.Default
    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<Conversation> conversations = new ArrayList<>();

    @Builder.Default
    @Column(name = "deactivated", nullable = false)
    private Boolean deactivated = false;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    public boolean isDeactivated() {
        return Boolean.TRUE.equals(deactivated);
    }

    public boolean isPendingDeletion() {
        return deletedAt != null;
    }
}