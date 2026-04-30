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
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "connected_repos")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConnectedRepo {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID organizationId;

    // ⚠️ REVIEW LATER: link to Project entity not yet finalized
    @Column(nullable = true)
    private UUID projectId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false)
    private String repositoryUrl;

    @Builder.Default
    @Column(nullable = false)
    private String defaultBranch = "main";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RepoProvider provider;

    // ⚠️ REVIEW LATER: encryption at rest for accessToken not yet decided — store as plain string for now with a clear comment
    @Column(nullable = true)
    private String accessToken;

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
    @Column(nullable = true)
    private Severity severityThreshold;

    @Column(nullable = true)
    private Integer requiredApprovals;

    @Column(nullable = true)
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
    @OneToMany(mappedBy = "connectedRepo", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PullRequest> pullRequests = new ArrayList<>();
}
