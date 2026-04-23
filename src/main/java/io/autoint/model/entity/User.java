package io.autoint.model.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import io.autoint.enums.UserRole;
import io.autoint.enums.UserStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = true, unique = true)
    private String username;

    @Column(nullable = true)
    private String password;

    @Column(nullable = true)
    private String email;

    @Column(nullable = true)
    private String firstName;

    @Column(nullable = true)
    private String lastName;

    @Column(nullable = true)
    private String passwordHash;               // review

    @Enumerated(EnumType.STRING)
    @Column(nullable = true)
    private UserRole role;                      // review with auth module

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = true)
    private UserStatus status = UserStatus.ACTIVE;

    @Column
    private UUID organizationId;

    @Column
    private String avatarUrl;
    // ⚠️ REVIEW LATER: avatarUrl storage — depends on storage strategy decision (S3/Cloudinary/local)

//    @Builder.Default
//    @Column(nullable = true)
//    private boolean mfaEnabled = false;

    @Builder.Default
    @Column(nullable = true)
    private boolean emailVerified = false;

    @CreationTimestamp
    @Column(nullable = true, updatable = false)
    private LocalDateTime createdAt;

    @Column
    private LocalDateTime lastLoginAt;

    @OneToOne(mappedBy = "user", fetch = FetchType.LAZY)
    private UserPreferences preferences;
}
