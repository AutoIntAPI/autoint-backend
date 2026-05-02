package io.autoint.model.entity;

import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.PRStatus;
import io.autoint.enums.Severity;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.ManyToOne;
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
@Table(name = "pull_requests")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PullRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "connected_repo_id", nullable = false)
    private ConnectedRepo connectedRepo;

    @Column(nullable = false)
    private Integer prNumber;

    @Column(nullable = false)
    private String title;

    @Column(length = 5000)
    private String description;

    @Column(nullable = false)
    private String author;

    @Column(nullable = false)
    private String sourceBranch;

    @Column(nullable = false)
    private String targetBranch;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PRStatus status;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AnalysisStatus analysisStatus = AnalysisStatus.PENDING;

    @Column(nullable = true)
    private UUID analysisJobId;

    @Column(nullable = true)
    private Instant analysisStartedAt;

    @Column(nullable = true)
    private Instant analysisCompletedAt;

    @Column(nullable = true)
    private UUID approvedBy;

    @Column(nullable = true)
    private Instant approvedAt;

    @Column(nullable = true)
    private String approvalComment;

    @Column(nullable = true)
    private UUID blockedBy;

    @Column(nullable = true)
    private Instant blockedAt;

    @Column(nullable = true)
    private String blockReason;

    @Column(length = 5000, nullable = true)
    private String llmSummary;

    @Column(nullable = true)
    private Double llmConfidence;

    @Builder.Default
    @ElementCollection
    @CollectionTable(name = "pr_suggested_actions", joinColumns = @JoinColumn(name = "pull_request_id"))
    @Column(name = "action")
    private List<String> llmSuggestedActions = new ArrayList<>();

    @Column(nullable = true)
    private Integer totalAffectedServices;

    @Enumerated(EnumType.STRING)
    @Column(nullable = true)
    private Severity estimatedBlastRadius;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    @Builder.Default
    @OneToMany(mappedBy = "pullRequest", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BreakingChange> breakingChanges = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "pullRequest", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PRComment> comments = new ArrayList<>();
}
