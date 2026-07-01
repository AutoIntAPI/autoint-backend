package io.autoint.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "projects")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne()
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 100)
    private String slug;

    @Column(length = 2000)
    private String description;

    @Builder.Default
    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Builder.Default
    @Column(name = "is_public", nullable = false)
    @JsonProperty("isPublic")
    private boolean isPublic = false;

    @Column(length = 5000)
    private String analysisInstructions;

    @Column(length = 100)
    private String preferredReviewStyle;

    @Builder.Default
    @Column(nullable = false)
    private boolean includeSecurityReview = true;

    @Builder.Default
    @Column(nullable = false)
    private int maxFixRetries = 3;

    @Builder.Default
    @Column(nullable = false)
    private double minFixConfidenceScore = 0.6;

    @Builder.Default
    @Column(nullable = false)
    private boolean allowFallbackConfidence = false;

    @Builder.Default
    @Column(nullable = false)
    private int maxFixAiCalls = 3;

    @Builder.Default
    @Column(nullable = false)
    private boolean scoreFixConfidence = false;

    @Builder.Default
    @Column(nullable = false)
    private boolean semanticFixReviewEnabled = false;

    @Builder.Default
    @Column(nullable = false)
    private double semanticFixMinConfidence = 0.7;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    @Builder.Default
    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProjectMember> members = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProjectRepoAttachment> repoAttachments = new ArrayList<>();

    @Builder.Default
    @Column(name = "automatic_fix", nullable = false)
    private boolean automaticFix = true;
}
