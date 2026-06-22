package io.autoint.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.Severity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "pull_request_analyses")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PullRequestAnalysis {

    @Id
    private UUID id;

    @OneToOne
    @MapsId
    @JoinColumn(name = "pull_request_id")
    private PullRequest pullRequest;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AnalysisStatus status = AnalysisStatus.PENDING;

    @Column(nullable = true)
    private UUID jobId;

    @Column(nullable = true)
    private Instant startedAt;

    @Column(nullable = true)
    private Instant completedAt;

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
}
