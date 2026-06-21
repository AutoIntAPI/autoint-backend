package io.autoint.controller.project;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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

import io.autoint.dto.project.AddProjectMemberRequest;
import io.autoint.dto.project.ProjectMemberActionResponse;
import io.autoint.dto.project.ProjectMemberListParams;
import io.autoint.dto.project.ProjectMemberSummaryResponse;
import io.autoint.dto.project.UpdateProjectMemberRoleRequest;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.project.ProjectMemberService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/members")
@Validated
@AllArgsConstructor
public class ProjectMemberController {

    private final ProjectMemberService projectMemberService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    @GetMapping
    public ResponseEntity<List<ProjectMemberSummaryResponse>> listProjectMembers(@PathVariable UUID projectId,
            @Valid @ModelAttribute ProjectMemberListParams params) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectMemberService.listMembers(projectId, userId, params));
    }

    @PostMapping
    public ResponseEntity<ProjectMemberActionResponse> addProjectMember(@PathVariable UUID projectId,
            @Valid @RequestBody AddProjectMemberRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectMemberService.addMember(projectId, userId, request));
    }

    @PatchMapping("/{userId}")
    public ResponseEntity<ProjectMemberActionResponse> updateProjectMemberRole(@PathVariable UUID projectId,
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateProjectMemberRoleRequest request) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(projectMemberService.updateMemberRole(projectId, callerId, userId, request));
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<io.autoint.dto.shared.MessageResponse> removeProjectMember(@PathVariable UUID projectId,
            @PathVariable UUID userId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        projectMemberService.removeMember(projectId, callerId, userId);
        return ResponseEntity.ok(io.autoint.dto.shared.MessageResponse.builder()
                .message("Project member removed successfully.")
                .build());
    }
}
