package io.autoint.model.entity;

import io.autoint.enums.RepoProvider;
import io.autoint.enums.RepoStatus;
import io.autoint.enums.Severity;
import io.autoint.enums.WebhookStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "repos", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"provider", "full_name"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Repo {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RepoProvider provider;

    @Column(nullable = false)
    private String name;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(nullable = false)
    private String repositoryUrl;

    @Builder.Default
    @Column(nullable = false)
    private String defaultBranch = "main";

    // ⚠️ REVIEW LATER: encryption at rest for accessToken not yet decided — stored as plain string for now
    @Column
    private String accessToken;

    @jakarta.persistence.ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "github_installation_id")
    private GitHubInstallation githubInstallation;

    @Column(nullable = false)
    private String webhookSecret;

    @Column(nullable = false)
    private String webhookUrl;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private WebhookStatus webhookStatus = WebhookStatus.ACTIVE;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RepoStatus status = RepoStatus.CONNECTED;

    @Builder.Default
    @Column(nullable = false)
    private boolean autoAnalyze = true;

    @Enumerated(EnumType.STRING)
    @Column
    private Severity severityThreshold;

    // ⚠️ REVIEW LATER: requiredApprovals is an approval gate count — type is Integer to allow null (not configured)
    @Column
    private Integer requiredApprovals;

    @Column
    private Instant lastAnalyzedAt;

    @Column(nullable = false)
    private UUID connectedBy;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    @Builder.Default
    @OneToMany(mappedBy = "repo", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PullRequest> pullRequests = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "repo", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProjectRepoAttachment> projectAttachments = new ArrayList<>();
}
