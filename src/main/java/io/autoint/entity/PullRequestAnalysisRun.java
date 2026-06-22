package io.autoint.entity;

import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.AnalysisTrigger;
import io.autoint.enums.Severity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "pull_request_analysis_runs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PullRequestAnalysisRun {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pull_request_id", nullable = false)
    private PullRequest pullRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requested_by", nullable = false)
    private User requestedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AnalysisTrigger trigger;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AnalysisStatus status = AnalysisStatus.PENDING;

    @Builder.Default
    @Column(name = "is_current", nullable = false)
    private boolean current = true;

    private String gatewayTaskId;

    @Column(length = 5000)
    private String summary;
    private Double confidence;

    @Builder.Default
    @ElementCollection
    @CollectionTable(name = "analysis_run_suggested_actions", joinColumns = @JoinColumn(name = "analysis_run_id"))
    @Column(name = "action", length = 2000)
    private List<String> suggestedActions = new ArrayList<>();

    private Integer totalAffectedServices;
    @Enumerated(EnumType.STRING)
    private Severity estimatedBlastRadius;
    private String errorCode;
    @Column(length = 5000)
    private String errorMessage;
    private Instant startedAt;
    private Instant nextPollAt;
    private Instant completedAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    @Builder.Default
    @OneToMany(mappedBy = "analysisRun", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BreakingChange> breakingChanges = new ArrayList<>();
}
