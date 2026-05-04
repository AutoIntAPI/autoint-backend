package io.autoint.repository;

import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.PRStatus;
import io.autoint.model.entity.PullRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PullRequestRepository extends JpaRepository<PullRequest, UUID> {

    List<PullRequest> findByRepoId(UUID repoId);

    List<PullRequest> findByRepoIdAndStatus(UUID repoId, PRStatus status);

    List<PullRequest> findByRepoIdAndAnalysisStatus(UUID repoId, AnalysisStatus status);

    @Query("SELECT COUNT(pr) FROM PullRequest pr WHERE pr.repo.id = :repoId AND pr.analysisStatus = 'COMPLETED'")
    long countByRepoIdAndAnalysisStatusCompleted(@Param("repoId") UUID repoId);

    boolean existsByRepoIdAndPrNumber(UUID repoId, int prNumber);
}
