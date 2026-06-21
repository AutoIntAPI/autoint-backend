package io.autoint.controller.project;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.project.CreateProjectRequest;
import io.autoint.dto.project.DeleteProjectRequest;
import io.autoint.dto.project.ProjectDetailResponse;
import io.autoint.dto.project.ProjectListParams;
import io.autoint.dto.project.ProjectSummaryResponse;
import io.autoint.dto.project.UpdateProjectRequest;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.project.ProjectService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;

@RestController
@Validated
@AllArgsConstructor
@RequestMapping("/api/v1")
public class ProjectController {

    private final ProjectService projectService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    @GetMapping("/organizations/{organizationId}/projects")
    public ResponseEntity<List<ProjectSummaryResponse>> listProjects(
            @PathVariable UUID organizationId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        ProjectListParams params = ProjectListParams.builder()
                .organizationId(organizationId)
                .search(search)
                .active(active)
                .build();
        return ResponseEntity.ok(projectService.listProjects(organizationId, userId, params));
    }

    @PostMapping("/organizations/{organizationId}/projects")
    public ResponseEntity<ProjectDetailResponse> createProject(
            @PathVariable UUID organizationId,
            @Valid @RequestBody CreateProjectRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectService.createProject(organizationId, userId, request));
    }

    @GetMapping("/projects/{projectId}")
    public ResponseEntity<ProjectDetailResponse> getProjectById(@PathVariable UUID projectId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectService.getProject(projectId, userId));
    }

    @PatchMapping("/projects/{projectId}")
    public ResponseEntity<ProjectDetailResponse> updateProject(@PathVariable UUID projectId,
            @Valid @RequestBody UpdateProjectRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectService.updateProject(projectId, userId, request));
    }

    @PostMapping("/projects/{projectId}/deletion")
    public ResponseEntity<io.autoint.dto.shared.MessageResponse> deleteProject(@PathVariable UUID projectId,
            @Valid @RequestBody DeleteProjectRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        projectService.deleteProject(projectId, userId, request);
        return ResponseEntity.ok(io.autoint.dto.shared.MessageResponse.builder()
                .message("Project deleted successfully.")
                .build());
    }
}
