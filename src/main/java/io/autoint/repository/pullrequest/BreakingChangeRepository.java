package io.autoint.repository.pullrequest;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import io.autoint.entity.BreakingChange;

public interface BreakingChangeRepository extends JpaRepository<BreakingChange, UUID> {

    List<BreakingChange> findByPullRequestId(UUID prId);

    List<BreakingChange> findByAnalysisRunId(UUID analysisRunId);

    long countByPullRequestId(UUID prId);
}
