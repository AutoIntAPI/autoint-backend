package io.autoint.repository.pullrequest;

import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.enums.AnalysisStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

public interface PullRequestAnalysisRunRepository extends JpaRepository<PullRequestAnalysisRun, UUID> {
    List<PullRequestAnalysisRun> findByPullRequestIdOrderByCreatedAtDesc(UUID pullRequestId);
    Optional<PullRequestAnalysisRun> findByIdAndPullRequestId(UUID id, UUID pullRequestId);
    Optional<PullRequestAnalysisRun> findFirstByPullRequestIdAndCurrentTrueOrderByCreatedAtDesc(UUID pullRequestId);
    boolean existsByPullRequestIdAndStatusIn(UUID pullRequestId, List<AnalysisStatus> statuses);
    long countByPullRequest_RepoIdAndStatusAndGatewayPrIdIsNotNull(UUID repoId, AnalysisStatus status);
    List<PullRequestAnalysisRun> findByStatusAndNextPollAtLessThanEqual(AnalysisStatus status, Instant now);

    @EntityGraph(attributePaths = {"pullRequest", "pullRequest.repo", "project", "requestedBy"})
    Optional<PullRequestAnalysisRun> findDetailedById(UUID id);

}
