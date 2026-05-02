package io.autoint.controller;

import io.autoint.model.dto.request.CreateProjectRequest;
import io.autoint.model.dto.request.DeleteProjectRequest;
import io.autoint.model.dto.request.ProjectListParams;
import io.autoint.model.dto.request.UpdateProjectRequest;
import io.autoint.model.dto.response.ProjectDetailResponse;
import io.autoint.model.dto.response.ProjectSummaryResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.ProjectService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
public class ProjectController {

    private final ProjectService projectService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    public ProjectController(ProjectService projectService,
                             AuthenticatedUserContextService authenticatedUserContextService) {
        this.projectService = projectService;
        this.authenticatedUserContextService = authenticatedUserContextService;
    }

    @GetMapping("/organizations/{organizationId}/projects")
    public ResponseEntity<List<ProjectSummaryResponse>> listProjects(@PathVariable UUID organizationId,
                                                                     @Valid @ModelAttribute ProjectListParams params) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectService.listProjects(organizationId, userId, params));
    }

    @PostMapping("/organizations/{organizationId}/projects")
    public ResponseEntity<ProjectDetailResponse> createProject(@PathVariable UUID organizationId,
                                                               @Valid @RequestBody CreateProjectRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED).body(projectService.createProject(organizationId, userId, request));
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

    @PostMapping("/projects/{projectId}/delete")
    public ResponseEntity<Void> deleteProject(@PathVariable UUID projectId,
                                              @Valid @RequestBody DeleteProjectRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        projectService.deleteProject(projectId, userId, request);
        return ResponseEntity.noContent().build();
    }
}
