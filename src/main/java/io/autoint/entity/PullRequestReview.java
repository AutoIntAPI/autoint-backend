package io.autoint.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "pull_request_reviews")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PullRequestReview {

    @Id
    private UUID id;

    @OneToOne
    @MapsId
    @JoinColumn(name = "pull_request_id")
    private PullRequest pullRequest;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "approved_by")
    private User approvedBy;

    @Column(nullable = true)
    private Instant approvedAt;

    @Column(nullable = true)
    private String approvalComment;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "blocked_by")
    private User blockedBy;

    @Column(nullable = true)
    private Instant blockedAt;

    @Column(nullable = true)
    private String blockReason;
}
