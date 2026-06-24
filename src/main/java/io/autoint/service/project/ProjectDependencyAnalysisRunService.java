package io.autoint.service.project;

import io.autoint.entity.Project;
import io.autoint.entity.ProjectDependencyAnalysisRun;
import io.autoint.repository.project.ProjectDependencyAnalysisRunRepository;
import io.autoint.repository.project.ProjectRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProjectDependencyAnalysisRunService {
    private final ProjectDependencyAnalysisRunRepository runRepository;
    private final ProjectRepository projectRepository;

    @Transactional
    public ProjectDependencyAnalysisRun create(UUID projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new io.autoint.exception.NotFoundException("Project not found: " + projectId));

        ProjectDependencyAnalysisRun run = ProjectDependencyAnalysisRun.builder()
                .analysisRunId(UUID.randomUUID())
                .project(project)
                .build();
        return runRepository.save(run);
    }

    @Transactional(readOnly = true)
    public ProjectDependencyAnalysisRun find(UUID analysisRunId) {
        return runRepository.findById(analysisRunId).orElse(null);
    }
}
