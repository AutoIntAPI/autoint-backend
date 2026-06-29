package io.autoint.entity;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import io.autoint.enums.FixRunStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "pull_request_fix_runs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PullRequestFixRun {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne( optional = false)
    @JoinColumn(name = "analysis_run_id", nullable = false)
    private PullRequestAnalysisRun analysisRun;

    @ManyToOne( optional = false)
    @JoinColumn(name = "target_repo_id", nullable = false)
    private Repo targetRepo;

    @ManyToOne( optional = false)
    @JoinColumn(name = "requested_by", nullable = false)
    private User requestedBy;

    @Column(nullable = false)
    private String downstreamServiceId;
    private String gatewayRunId;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FixRunStatus status = FixRunStatus.PENDING;

    @Lob private String interruptPayload;
    @Lob private String generatedPatch;
    @Lob private String formattedPatch;
    @Column(length = 5000) private String patchExplanation;
    private Double confidence;
    @Lob private String validationPayload;
    @Builder.Default private int retryCount = 0;
    private String resultPrUrl;
    private Integer resultPrNumber;
    private String resultBranch;
    private String resultCommitSha;
    private String errorCode;
    @Column(length = 5000) private String errorMessage;
    private Instant startedAt;
    private Instant reviewedAt;
    private Instant completedAt;

    @CreationTimestamp @Column(nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp @Column(nullable = false)
    private Instant updatedAt;
}
