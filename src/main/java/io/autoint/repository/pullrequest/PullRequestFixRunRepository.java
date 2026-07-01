package io.autoint.repository.pullrequest;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import io.autoint.entity.PullRequestFixRun;
import io.autoint.enums.FixRunStatus;

public interface PullRequestFixRunRepository extends JpaRepository<PullRequestFixRun, UUID> {
	List<PullRequestFixRun> findByAnalysisRunPullRequestIdOrderByCreatedAtDesc(UUID pullRequestId);

	@EntityGraph(attributePaths = {
			"targetRepo",
			"analysisRun",
			"analysisRun.pullRequest",
			"analysisRun.pullRequest.repo",
			"requestedBy" })
	List<PullRequestFixRun> findByAnalysisRunProjectIdOrderByCreatedAtDesc(UUID projectId);

	@EntityGraph(attributePaths = { "targetRepo", "targetRepo.githubInstallation", "analysisRun",
			"analysisRun.pullRequest" })
	Optional<PullRequestFixRun> findByIdAndAnalysisRunPullRequestId(UUID id, UUID pullRequestId);

	@EntityGraph(attributePaths = {
			"targetRepo",
			"targetRepo.githubInstallation",
			"analysisRun",
			"analysisRun.pullRequest",
			"analysisRun.pullRequest.repo",
			"analysisRun.pullRequest.repo.githubInstallation",
			"requestedBy" })
	Optional<PullRequestFixRun> findByIdAndAnalysisRunProjectId(UUID id, UUID projectId);

	@EntityGraph(attributePaths = {
			"targetRepo",
			"targetRepo.githubInstallation",
			"analysisRun",
			"analysisRun.project",
			"analysisRun.pullRequest",
			"analysisRun.pullRequest.repo",
			"analysisRun.pullRequest.repo.githubInstallation" })
	Optional<PullRequestFixRun> findDetailedById(UUID id);

	boolean existsByAnalysisRunPullRequestIdAndDownstreamServiceIdAndStatusIn(
			UUID pullRequestId, String downstreamServiceId, List<FixRunStatus> statuses);
}
