package io.autoint.entity;

import io.autoint.enums.BreakingChangeType;
import io.autoint.enums.Severity;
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

@Entity
@Table(name = "breaking_changes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BreakingChange {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pull_request_id", nullable = false)
    private PullRequest pullRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "analysis_run_id")
    private PullRequestAnalysisRun analysisRun;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BreakingChangeType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Severity severity;

    @Column(nullable = false)
    private String apiEndpoint;

    @Column(length = 2000)
    private String description;

    @Column(length = 2000)
    private String recommendation;

    @Builder.Default
    @ElementCollection
    @CollectionTable(name = "breaking_change_affected_services", joinColumns = @JoinColumn(name = "breaking_change_id"))
    @Column(name = "service_name")
    private List<String> affectedServices = new ArrayList<>();

    @Column(length = 5000, nullable = true)
    private String diffSnippet;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
