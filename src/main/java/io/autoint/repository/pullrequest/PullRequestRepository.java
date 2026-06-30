package io.autoint.repository.pullrequest;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.autoint.entity.PullRequest;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.PRStatus;
import jakarta.persistence.LockModeType;

public interface PullRequestRepository extends JpaRepository<PullRequest, UUID> {

	List<PullRequest> findByRepoId(UUID repoId);

	List<PullRequest> findByRepoIdAndStatus(UUID repoId, PRStatus status);

	List<PullRequest> findByRepoIdAndAnalysisStatus(UUID repoId, AnalysisStatus status);

	@Query("""
			SELECT pr
			FROM PullRequest pr
			JOIN ProjectRepoAttachment a ON a.repo.id = pr.repo.id
			WHERE a.project.id = :projectId
			  AND pr.repo.id = :repositoryId
			""")
	List<PullRequest> findByProjectIdAndRepositoryId(
			@Param("projectId") UUID projectId,
			@Param("repositoryId") UUID repositoryId);

	@Query("SELECT pr FROM PullRequest pr JOIN ProjectRepoAttachment a ON a.repo.id = pr.repo.id WHERE a.project.id = :projectId")
	List<PullRequest> findByProjectId(@Param("projectId") UUID projectId);

	@Query("SELECT COUNT(pr) FROM PullRequest pr WHERE pr.repo.id = :repoId AND pr.analysisStatus = 'COMPLETED'")
	long countByRepoIdAndAnalysisStatusCompleted(@Param("repoId") UUID repoId);

	boolean existsByRepoIdAndPrNumber(UUID repoId, int prNumber);

	Optional<PullRequest> findByRepoIdAndPrNumber(UUID repoId, int prNumber);

	@EntityGraph(attributePaths = {"repo", "repo.githubInstallation"})
	Optional<PullRequest> findDetailedById(UUID id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT pr FROM PullRequest pr WHERE pr.id = :prId")
	Optional<PullRequest> findByIdForUpdate(@Param("prId") UUID prId);

	@Query("SELECT a.project.id FROM ProjectRepoAttachment a JOIN PullRequest pr ON pr.repo.id = a.repo.id WHERE pr.id = :prId")
	List<UUID> findProjectIdsByPrId(@Param("prId") UUID prId);
}
