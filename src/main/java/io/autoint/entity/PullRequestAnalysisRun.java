package io.autoint.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.AnalysisTrigger;
import io.autoint.enums.Severity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "pull_request_analysis_runs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PullRequestAnalysisRun {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne( optional = false)
    @JoinColumn(name = "pull_request_id", nullable = false)
    private PullRequest pullRequest;

    @ManyToOne( optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne( optional = true)
    @JoinColumn(name = "requested_by", nullable = true)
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
    private String gatewayPrId;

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

}
