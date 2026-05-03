package io.autoint.controller;

import io.autoint.model.dto.request.AddProjectMemberRequest;
import io.autoint.model.dto.request.ProjectMemberListParams;
import io.autoint.model.dto.request.UpdateProjectMemberRoleRequest;
import io.autoint.model.dto.response.ProjectMemberSummaryResponse;
import io.autoint.model.dto.response.ProjectMemberActionResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.ProjectMemberService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/projects/{projectId}/members")
@Validated
public class ProjectMemberController {

    private final ProjectMemberService projectMemberService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    public ProjectMemberController(ProjectMemberService projectMemberService,
                                   AuthenticatedUserContextService authenticatedUserContextService) {
        this.projectMemberService = projectMemberService;
        this.authenticatedUserContextService = authenticatedUserContextService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<ProjectMemberSummaryResponse>> listProjectMembers(@PathVariable UUID projectId,
                                                                                 @Valid @ModelAttribute ProjectMemberListParams params) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectMemberService.listMembers(projectId, userId, params));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ProjectMemberActionResponse> addProjectMember(@PathVariable UUID projectId,
                                                                        @Valid @RequestBody AddProjectMemberRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(projectMemberService.addMember(projectId, userId, request));
    }

    @PatchMapping("/{userId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ProjectMemberActionResponse> updateProjectMemberRole(@PathVariable UUID projectId,
                                                                               @PathVariable UUID userId,
                                                                               @Valid @RequestBody UpdateProjectMemberRoleRequest request) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectMemberService.updateMemberRole(projectId, callerId, userId, request));
    }

    @DeleteMapping("/{userId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> removeProjectMember(@PathVariable UUID projectId,
                                                    @PathVariable UUID userId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        projectMemberService.removeMember(projectId, callerId, userId);
        return ResponseEntity.noContent().build();
    }
}
