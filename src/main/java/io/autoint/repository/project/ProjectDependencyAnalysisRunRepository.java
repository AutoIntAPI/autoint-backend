package io.autoint.repository.project;

import io.autoint.entity.ProjectDependencyAnalysisRun;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectDependencyAnalysisRunRepository extends JpaRepository<ProjectDependencyAnalysisRun, UUID> {
}
