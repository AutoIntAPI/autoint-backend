package io.autoint.service.project;

import com.fasterxml.jackson.databind.JsonNode;
import io.autoint.dto.project.DependencyAnalysisCallbackRequest;
import io.autoint.dto.project.DependencyAnalysisRunResponse;
import io.autoint.entity.Project;
import io.autoint.entity.ProjectDependencyAnalysisRun;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.ProjectRole;
import io.autoint.event.ProjectDependencyAnalysisCompletedEvent;
import io.autoint.event.ProjectDependencyAnalysisFailedEvent;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.project.ProjectDependencyAnalysisRunRepository;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.security.context.AuthorizationService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProjectDependencyAnalysisRunService {
    private final ProjectDependencyAnalysisRunRepository runRepository;
    private final ProjectRepository projectRepository;
    private final ProjectRepoAttachmentRepository projectAttachmentRepository;
    private final AuthorizationService authorizationService;
    private final ApplicationEventPublisher eventPublisher;
    private static final List<AnalysisStatus> ACTIVE_STATUSES =
            List.of(AnalysisStatus.PENDING, AnalysisStatus.IN_PROGRESS);

    @Transactional
    public DependencyAnalysisRunResponse createQueuedRun(UUID projectId, UUID callerId) {
        return toResponse(createQueuedRunForDispatch(projectId, callerId).run());
    }

    @Transactional
    public DependencyAnalysisRunCreation createQueuedRunForDispatch(UUID projectId, UUID callerId) {
        if (callerId != null) {
            authorizationService.requireRole(callerId, projectId, ProjectRole.OWNER, ProjectRole.ADMIN);
        }
        return createRun(projectId);
    }

    @Transactional(readOnly = true)
    public List<DependencyAnalysisRunResponse> listRuns(UUID projectId, UUID callerId) {
        authorizationService.requireRole(callerId, projectId,
                ProjectRole.OWNER, ProjectRole.ADMIN, ProjectRole.CONTRIBUTOR, ProjectRole.VIEWER);
        projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
        return runRepository.findByProjectIdOrderByCreatedAtDesc(projectId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public DependencyAnalysisRunResponse getCurrentRun(UUID projectId, UUID callerId) {
        authorizationService.requireRole(callerId, projectId,
                ProjectRole.OWNER, ProjectRole.ADMIN, ProjectRole.CONTRIBUTOR, ProjectRole.VIEWER);
        projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
        ProjectDependencyAnalysisRun run = runRepository
                .findFirstByProjectIdAndCurrentTrueAndStatusOrderByCreatedAtDesc(projectId, AnalysisStatus.COMPLETED)
                .orElseThrow(() -> new NotFoundException("No completed dependency analysis exists for project: " + projectId));
        return toResponse(run);
    }

    @Transactional(readOnly = true)
    public ProjectDependencyAnalysisRun find(UUID analysisRunId) {
        return runRepository.findById(analysisRunId).orElse(null);
    }

    @Transactional(readOnly = true)
    public UUID getProjectId(UUID analysisRunId) {
        return runRepository.findWithProjectByAnalysisRunId(analysisRunId)
                .map(run -> run.getProject().getId())
                .orElseThrow(() -> new NotFoundException("Dependency analysis run not found: " + analysisRunId));
    }

    @Transactional
    public void markInProgress(UUID analysisRunId) {
        ProjectDependencyAnalysisRun run = require(analysisRunId);
        run.setStatus(AnalysisStatus.IN_PROGRESS);
        run.setProgressPercentage(Math.max(run.getProgressPercentage(), 1));
        if (run.getStartedAt() == null) {
            run.setStartedAt(Instant.now());
        }
        runRepository.save(run);
    }

    @Transactional
    public void markDispatchFailed(UUID analysisRunId, RuntimeException ex) {
        ProjectDependencyAnalysisRun run = require(analysisRunId);
        run.setStatus(AnalysisStatus.FAILED);
        run.setProgressPercentage(100);
        run.setErrorCode("DISPATCH_FAILED");
        run.setErrorMessage(trimError(ex.getMessage()));
        run.setCompletedAt(Instant.now());
        ProjectDependencyAnalysisRun saved = runRepository.save(run);
        publishDependencyAnalysisFailed(saved);
    }

    @Transactional
    public void markCompletedEmpty(UUID analysisRunId) {
        ProjectDependencyAnalysisRun run = requireWithProject(analysisRunId);
        run.setStatus(AnalysisStatus.COMPLETED);
        run.setProgressPercentage(100);
        run.setCurrent(true);
        run.setRepoCount(0);
        run.setErrorCode(null);
        run.setErrorMessage(null);
        if (run.getStartedAt() == null) {
            run.setStartedAt(Instant.now());
        }
        run.setCompletedAt(Instant.now());
        runRepository.markProjectRunsNotCurrent(run.getProject().getId(), run.getAnalysisRunId());
        ProjectDependencyAnalysisRun saved = runRepository.save(run);
        publishDependencyAnalysisCompleted(saved);
    }

    @Transactional
    public void applyCallback(UUID analysisRunId, DependencyAnalysisCallbackRequest request) {
        if (request.analysisRunId() == null || !analysisRunId.equals(request.analysisRunId())) {
            throw new BadRequestException("Callback analysis_id does not match URL path: " + analysisRunId);
        }

        ProjectDependencyAnalysisRun run = requireWithProject(analysisRunId);
        UUID storedProjectId = run.getProject().getId();
        if (request.projectId() == null || !storedProjectId.toString().equals(request.projectId())) {
            throw new BadRequestException("Callback project_id does not match stored project: " + storedProjectId);
        }
        if (run.getStatus() == AnalysisStatus.COMPLETED || run.getStatus() == AnalysisStatus.FAILED) {
            log.info("Ignoring duplicate terminal dependency analysis callback. analysisRunId={}, projectId={}, currentStatus={}",
                    analysisRunId, storedProjectId, run.getStatus());
            return;
        }

        AnalysisStatus status = parseStatus(request.status());
        run.setStatus(status);
        run.setProgressPercentage(resolveProgress(status, request));
        if (run.getStartedAt() == null && (status == AnalysisStatus.IN_PROGRESS || status == AnalysisStatus.COMPLETED)) {
            run.setStartedAt(Instant.now());
        }

        if (status == AnalysisStatus.COMPLETED) {
            run.setCurrent(true);
            run.setErrorCode(null);
            run.setErrorMessage(null);
            run.setCompletedAt(Instant.now());
            runRepository.markProjectRunsNotCurrent(storedProjectId, run.getAnalysisRunId());
        } else if (status == AnalysisStatus.FAILED) {
            run.setCurrent(false);
            run.setErrorCode(resolveErrorCode(request.error()));
            run.setErrorMessage(resolveErrorMessage(request.error()));
            run.setCompletedAt(Instant.now());
        }

        ProjectDependencyAnalysisRun saved = runRepository.save(run);
        if (status == AnalysisStatus.COMPLETED) {
            publishDependencyAnalysisCompleted(saved);
        } else if (status == AnalysisStatus.FAILED) {
            publishDependencyAnalysisFailed(saved);
        }
        log.info("Dependency analysis callback applied. analysisRunId={}, projectId={}, status={}, progress={}",
                analysisRunId, storedProjectId, status, run.getProgressPercentage());
    }

    private synchronized DependencyAnalysisRunCreation createRun(UUID projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
        ProjectDependencyAnalysisRun activeRun = runRepository
                .findFirstByProjectIdAndStatusInOrderByCreatedAtDesc(projectId, ACTIVE_STATUSES)
                .orElse(null);
        if (activeRun != null) {
            log.info("Reusing active dependency analysis run. projectId={}, analysisRunId={}, status={}",
                    projectId, activeRun.getAnalysisRunId(), activeRun.getStatus());
            return new DependencyAnalysisRunCreation(activeRun, false);
        }
        int repoCount = projectAttachmentRepository.findReposByProjectId(projectId).size();

        ProjectDependencyAnalysisRun run = ProjectDependencyAnalysisRun.builder()
                .analysisRunId(UUID.randomUUID())
                .project(project)
                .repoCount(repoCount)
                .status(repoCount == 0 ? AnalysisStatus.COMPLETED : AnalysisStatus.PENDING)
                .progressPercentage(repoCount == 0 ? 100 : 0)
                .current(repoCount == 0)
                .startedAt(Instant.now())
                .completedAt(repoCount == 0 ? Instant.now() : null)
                .build();
        ProjectDependencyAnalysisRun saved = runRepository.save(run);
        if (repoCount == 0) {
            runRepository.markProjectRunsNotCurrent(projectId, saved.getAnalysisRunId());
            publishDependencyAnalysisCompleted(saved);
        }
        return new DependencyAnalysisRunCreation(saved, true);
    }

    private void publishDependencyAnalysisCompleted(ProjectDependencyAnalysisRun run) {
        eventPublisher.publishEvent(new ProjectDependencyAnalysisCompletedEvent(
                run.getAnalysisRunId(),
                run.getProject().getId()));
    }

    private void publishDependencyAnalysisFailed(ProjectDependencyAnalysisRun run) {
        eventPublisher.publishEvent(new ProjectDependencyAnalysisFailedEvent(
                run.getAnalysisRunId(),
                run.getProject().getId()));
    }

    private ProjectDependencyAnalysisRun require(UUID analysisRunId) {
        return runRepository.findById(analysisRunId)
                .orElseThrow(() -> new NotFoundException("Dependency analysis run not found: " + analysisRunId));
    }

    private ProjectDependencyAnalysisRun requireWithProject(UUID analysisRunId) {
        return runRepository.findWithProjectByAnalysisRunId(analysisRunId)
                .orElseThrow(() -> new NotFoundException("Dependency analysis run not found: " + analysisRunId));
    }

    private AnalysisStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            throw new BadRequestException("Callback status is required.");
        }
        try {
            return AnalysisStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unsupported dependency analysis status: " + status);
        }
    }

    private Integer resolveProgress(AnalysisStatus status, DependencyAnalysisCallbackRequest request) {
        Integer explicit = request.progressPercentage() != null ? request.progressPercentage() : request.progress();
        if (explicit != null) {
            return Math.max(0, Math.min(100, explicit));
        }
        return switch (status) {
            case PENDING -> 0;
            case IN_PROGRESS -> 50;
            case COMPLETED, FAILED -> 100;
        };
    }

    private String resolveErrorCode(JsonNode error) {
        if (error != null && error.hasNonNull("code")) {
            return trimError(error.get("code").asText());
        }
        return "DEPENDENCY_ANALYSIS_FAILED";
    }

    private String resolveErrorMessage(JsonNode error) {
        if (error == null || error.isNull()) {
            return "Dependency analysis failed.";
        }
        if (error.hasNonNull("message")) {
            return trimError(error.get("message").asText());
        }
        return trimError(error.toString());
    }

    private String trimError(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > 5000 ? trimmed.substring(0, 5000) : trimmed;
    }

    public DependencyAnalysisRunResponse toResponse(ProjectDependencyAnalysisRun run) {
        return DependencyAnalysisRunResponse.builder()
                .analysisRunId(run.getAnalysisRunId())
                .projectId(run.getProject().getId())
                .status(run.getStatus().name())
                .progressPercentage(run.getProgressPercentage())
                .current(run.isCurrent())
                .repoCount(run.getRepoCount())
                .errorCode(run.getErrorCode())
                .errorMessage(run.getErrorMessage())
                .startedAt(run.getStartedAt())
                .completedAt(run.getCompletedAt())
                .createdAt(run.getCreatedAt())
                .updatedAt(run.getUpdatedAt())
                .build();
    }

    public record DependencyAnalysisRunCreation(ProjectDependencyAnalysisRun run, boolean created) {
    }
}
