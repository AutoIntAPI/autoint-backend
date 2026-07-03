package io.autoint.repository.pullrequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.enums.AnalysisStatus;
import jakarta.persistence.LockModeType;

public interface PullRequestAnalysisRunRepository extends JpaRepository<PullRequestAnalysisRun, UUID> {
    List<PullRequestAnalysisRun> findByPullRequestIdOrderByCreatedAtDesc(UUID pullRequestId);

    Optional<PullRequestAnalysisRun> findByIdAndPullRequestId(UUID id, UUID pullRequestId);

    Optional<PullRequestAnalysisRun> findFirstByPullRequestIdAndCurrentTrueOrderByCreatedAtDesc(UUID pullRequestId);

    boolean existsByPullRequestIdAndStatusIn(UUID pullRequestId, List<AnalysisStatus> statuses);

    List<PullRequestAnalysisRun> findByProjectIdAndPullRequestIdOrderByCreatedAtDesc(UUID projectId,
            UUID pullRequestId);

    Optional<PullRequestAnalysisRun> findByIdAndProjectIdAndPullRequestId(UUID id, UUID projectId, UUID pullRequestId);

    Optional<PullRequestAnalysisRun> findFirstByProjectIdAndPullRequestIdAndCurrentTrueOrderByCreatedAtDesc(
            UUID projectId, UUID pullRequestId);

    boolean existsByProjectIdAndPullRequestIdAndStatusIn(
            UUID projectId, UUID pullRequestId, List<AnalysisStatus> statuses);

    long countByPullRequest_RepoIdAndStatus(UUID repoId, AnalysisStatus status);

    List<PullRequestAnalysisRun> findByStatusAndNextPollAtLessThanEqual(AnalysisStatus status, Instant now);

    @EntityGraph(attributePaths = { "pullRequest", "pullRequest.repo", "pullRequest.repo.githubInstallation", "project",
            "requestedBy" })
    List<PullRequestAnalysisRun> findTop100ByProjectIdOrderByCreatedAtDesc(UUID projectId);

    @EntityGraph(attributePaths = { "pullRequest", "pullRequest.repo", "project" })
    @Query("""
            SELECT run
            FROM PullRequestAnalysisRun run
            WHERE run.project.id = :projectId
              AND run.current = true
              AND run.status = io.autoint.enums.AnalysisStatus.COMPLETED
              AND run.pullRequest.status = io.autoint.enums.PRStatus.OPEN
            ORDER BY run.createdAt DESC
            """)
    List<PullRequestAnalysisRun> findCurrentCompletedOpenPrRunsByProjectId(@Param("projectId") UUID projectId);

    @EntityGraph(attributePaths = {
            "pullRequest",
            "pullRequest.repo",
            "pullRequest.repo.githubInstallation",
            "project",
            "requestedBy",
            "suggestedActions"
    })
    Optional<PullRequestAnalysisRun> findDetailedById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT run
            FROM PullRequestAnalysisRun run
            JOIN FETCH run.pullRequest pr
            WHERE run.id = :id
            """)
    Optional<PullRequestAnalysisRun> findByIdForUpdate(@Param("id") UUID id);

}
