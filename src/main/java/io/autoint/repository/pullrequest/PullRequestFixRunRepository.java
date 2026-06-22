package io.autoint.repository.pullrequest;

import io.autoint.entity.PullRequestFixRun;
import io.autoint.enums.FixRunStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

public interface PullRequestFixRunRepository extends JpaRepository<PullRequestFixRun, UUID> {
    List<PullRequestFixRun> findByAnalysisRunPullRequestIdOrderByCreatedAtDesc(UUID pullRequestId);
    @EntityGraph(attributePaths = {"targetRepo", "analysisRun", "analysisRun.pullRequest"})
    Optional<PullRequestFixRun> findByIdAndAnalysisRunPullRequestId(UUID id, UUID pullRequestId);
    boolean existsByAnalysisRunPullRequestIdAndDownstreamServiceIdAndStatusIn(
            UUID pullRequestId, String downstreamServiceId, List<FixRunStatus> statuses);
}
