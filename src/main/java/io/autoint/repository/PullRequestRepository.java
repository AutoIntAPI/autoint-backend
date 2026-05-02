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

    List<PullRequest> findByConnectedRepoId(UUID repoId);

    List<PullRequest> findByConnectedRepoIdAndStatus(UUID repoId, PRStatus status);

    List<PullRequest> findByConnectedRepoIdAndAnalysisStatus(UUID repoId, AnalysisStatus status);

    @Query("SELECT COUNT(pr) FROM PullRequest pr WHERE pr.connectedRepo.id = :repoId AND pr.analysisStatus = 'COMPLETED'")
    long countByConnectedRepoIdAndAnalysisStatusCompleted(@Param("repoId") UUID repoId);

    boolean existsByConnectedRepoIdAndPrNumber(UUID repoId, int prNumber);
}
