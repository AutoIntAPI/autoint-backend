package io.autoint.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import io.autoint.enums.PRStatus;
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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "repo_id", nullable = false)
    private Repo repo;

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

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    @Builder.Default
    @OneToOne(mappedBy = "pullRequest", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private PullRequestAnalysis analysis = new PullRequestAnalysis();

    @Builder.Default
    @OneToOne(mappedBy = "pullRequest", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private PullRequestReview review = new PullRequestReview();

    @Builder.Default
    @OneToMany(mappedBy = "pullRequest", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<BreakingChange> breakingChanges = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "pullRequest", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<PRComment> comments = new ArrayList<>();

    public PullRequestAnalysis getAnalysis() {
        if (analysis == null) {
            analysis = new PullRequestAnalysis();
        }
        analysis.setPullRequest(this);
        return analysis;
    }

    public void setAnalysis(PullRequestAnalysis analysis) {
        this.analysis = analysis != null ? analysis : new PullRequestAnalysis();
        this.analysis.setPullRequest(this);
    }

    public PullRequestReview getReview() {
        if (review == null) {
            review = new PullRequestReview();
        }
        review.setPullRequest(this);
        return review;
    }

    public void setReview(PullRequestReview review) {
        this.review = review != null ? review : new PullRequestReview();
        this.review.setPullRequest(this);
    }

    @PrePersist
    @PreUpdate
    private void initializeChildren() {
        setAnalysis(analysis);
        setReview(review);
        if (breakingChanges == null) {
            breakingChanges = new ArrayList<>();
        }
        if (comments == null) {
            comments = new ArrayList<>();
        }
    }
}
