package io.autoint.controller.project;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.pullrequest.ProjectFixRunDetailResponse;
import io.autoint.dto.pullrequest.ProjectFixRunMetadataResponse;
import io.autoint.enums.ProjectRole;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.pullrequest.workflow.ProjectFixRunQueryService;
import lombok.RequiredArgsConstructor;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/v1/projects/{projectId}/fix-runs")
public class ProjectFixRunController {
    private final ProjectFixRunQueryService queryService;
    private final AuthenticatedUserContextService authenticatedUserContextService;
    private final AuthorizationService authorizationService;

    @GetMapping
    public ResponseEntity<List<ProjectFixRunMetadataResponse>> list(@PathVariable UUID projectId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requireRole(userId, projectId,
                ProjectRole.OWNER, ProjectRole.ADMIN, ProjectRole.CONTRIBUTOR, ProjectRole.VIEWER);
        return ResponseEntity.ok(queryService.list(projectId));
    }

    @GetMapping("/{fixRunId}")
    public ResponseEntity<ProjectFixRunDetailResponse> get(
            @PathVariable UUID projectId,
            @PathVariable UUID fixRunId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        authorizationService.requireRole(userId, projectId,
                ProjectRole.OWNER, ProjectRole.ADMIN, ProjectRole.CONTRIBUTOR, ProjectRole.VIEWER);
        return ResponseEntity.ok(queryService.get(projectId, fixRunId));
    }
}
