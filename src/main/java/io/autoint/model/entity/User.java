package io.autoint.model.entity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;

import io.autoint.enums.UserRoleName;
import io.autoint.enums.UserStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OneToMany;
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

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = true)
    private String password;

    @Column(unique = true)
    private String googleId;

    @Column(unique = true)
    private String githubId;

    private String displayName;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role_name", nullable = false)
    @Builder.Default
    private Set<UserRoleName> roles = new HashSet<>();

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = true)
    private UserStatus status = UserStatus.ACTIVE;

    @Column
    private String avatarUrl;

    @Column(columnDefinition = "BYTEA")
    private byte[] avatarData;

    @Column
    private String avatarContentType;

    @Column
    private String avatarFileName;

    // @Builder.Default
    // @Column(nullable = true)
    // private boolean mfaEnabled = false;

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

    @OneToMany(mappedBy = "user", fetch = FetchType.LAZY)
    @Builder.Default
    private List<OrganizationMember> organizationMemberships = new ArrayList<>();

    @OneToMany(mappedBy = "user", fetch = FetchType.LAZY)
    @Builder.Default
    private List<ProjectMember> projectMemberships = new ArrayList<>();

    public List<Organization> getOrganizations() {
        return organizationMemberships.stream()
                // TODO
                // .filter(m -> m.getStatus() == OrganizationMemberStatus.ACTIVE)
                .map(OrganizationMember::getOrganization)
                .toList();
    }

    public List<Project> getProjectsByOrg(UUID organizationId) {
        return projectMemberships.stream()
                .filter(m -> m.getProject().getOrganization().getId().equals(organizationId))
                .map(ProjectMember::getProject)
                .toList();
    }
}
