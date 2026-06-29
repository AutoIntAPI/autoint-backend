package io.autoint.controller.project;

import io.autoint.dto.project.DependencyGraphResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.project.ProjectDependencyGraphService;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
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
@RequestMapping("/api/v1/projects/{projectId}/dependency-graph")
public class ProjectDependencyGraphController {
    private final ProjectDependencyGraphService graphService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    @GetMapping
    public CompletableFuture<ResponseEntity<DependencyGraphResponse>> getGraph(@PathVariable UUID projectId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return graphService.getGraphAsync(projectId, userId).thenApply(ResponseEntity::ok);
    }
}
