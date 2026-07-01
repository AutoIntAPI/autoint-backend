package io.autoint.repository.project;

import io.autoint.entity.ProjectDependencyAnalysisRun;
import io.autoint.enums.AnalysisStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectDependencyAnalysisRunRepository extends JpaRepository<ProjectDependencyAnalysisRun, UUID> {
    @EntityGraph(attributePaths = "project")
    Optional<ProjectDependencyAnalysisRun> findWithProjectByAnalysisRunId(UUID analysisRunId);

    List<ProjectDependencyAnalysisRun> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

    Optional<ProjectDependencyAnalysisRun> findFirstByProjectIdAndStatusInOrderByCreatedAtDesc(
            UUID projectId, List<AnalysisStatus> statuses);

    Optional<ProjectDependencyAnalysisRun> findFirstByProjectIdOrderByCreatedAtDesc(UUID projectId);

    Optional<ProjectDependencyAnalysisRun> findFirstByProjectIdAndCurrentTrueAndStatusOrderByCreatedAtDesc(
            UUID projectId, AnalysisStatus status);

    @Modifying
    @Query("""
            UPDATE ProjectDependencyAnalysisRun run
            SET run.current = false
            WHERE run.project.id = :projectId
              AND run.analysisRunId <> :exceptRunId
            """)
    void markProjectRunsNotCurrent(@Param("projectId") UUID projectId, @Param("exceptRunId") UUID exceptRunId);
}
