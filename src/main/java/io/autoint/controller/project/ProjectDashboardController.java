package io.autoint.controller.project;

import io.autoint.dto.project.ProjectDashboardResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.project.ProjectDashboardService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/v1/projects/{projectId}/dashboard")
public class ProjectDashboardController {
    private final ProjectDashboardService dashboardService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    @GetMapping
    public ResponseEntity<ProjectDashboardResponse> getDashboard(@PathVariable UUID projectId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(dashboardService.getDashboard(projectId, userId));
    }
}
