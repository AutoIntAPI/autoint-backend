package io.autoint.controller;

import io.autoint.model.dto.request.SetProjectMemberRequest;
import io.autoint.model.dto.response.ProjectMemberSummaryResponse;
import io.autoint.model.dto.response.ProjectMemberActionResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.ProjectMemberService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
    public ResponseEntity<List<ProjectMemberSummaryResponse>> listProjectMembers(@PathVariable UUID projectId,
                                                                                 @RequestParam(required = false) String roleFilter) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectMemberService.listProjectMembers(projectId, userId, roleFilter));
    }

    @PutMapping("/{userId}")
    public ResponseEntity<ProjectMemberActionResponse> setProjectMember(@PathVariable UUID projectId,
                                                                        @PathVariable UUID userId,
                                                                        @Valid @RequestBody SetProjectMemberRequest request) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectMemberService.setProjectMember(projectId, callerId, userId, request));
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> removeProjectMember(@PathVariable UUID projectId,
                                                    @PathVariable UUID userId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        projectMemberService.removeProjectMember(projectId, callerId, userId);
        return ResponseEntity.noContent().build();
    }
}