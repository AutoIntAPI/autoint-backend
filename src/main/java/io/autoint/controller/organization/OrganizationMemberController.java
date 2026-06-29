package io.autoint.controller.organization;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.organization.AddOrUpdateOrganizationMemberRequest;
import io.autoint.dto.organization.OrganizationMemberResponse;
import io.autoint.dto.organization.UpdateOrganizationMemberRoleRequest;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.organization.OrganizationMemberService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;

@RestController
@RequestMapping("/api/v1/organizations/{organizationId}/members")
@Validated
@AllArgsConstructor
public class OrganizationMemberController {

    private final OrganizationMemberService organizationMemberService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    // GET /organizations/{organizationId}/members
    @GetMapping
    public ResponseEntity<List<OrganizationMemberResponse>> listMembers(
            @PathVariable UUID organizationId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(organizationMemberService.listMembers(organizationId, callerId));
    }

    // POST /organizations/{organizationId}/members
    @PostMapping
    public ResponseEntity<OrganizationMemberResponse> addMember(
            @PathVariable UUID organizationId,
            @Valid @RequestBody AddOrUpdateOrganizationMemberRequest request) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(organizationMemberService.addMember(organizationId, callerId, request));
    }

    // PATCH /organizations/{organizationId}/members/{userId}
    @PatchMapping("/{userId}")
    public ResponseEntity<OrganizationMemberResponse> updateMemberRole(
            @PathVariable UUID organizationId,
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateOrganizationMemberRoleRequest request) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(
                organizationMemberService.updateMemberRole(organizationId, callerId, userId, request));
    }

    // DELETE /organizations/{organizationId}/members/{userId}
    @DeleteMapping("/{userId}")
    public ResponseEntity<io.autoint.dto.shared.MessageResponse> removeMember(
            @PathVariable UUID organizationId,
            @PathVariable UUID userId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        organizationMemberService.removeMember(organizationId, callerId, userId);
        return ResponseEntity.ok(io.autoint.dto.shared.MessageResponse.builder()
                .message("Organization member removed successfully.")
                .build());
    }

    @PostMapping("/{userId}/transfer-ownership")
    public ResponseEntity<List<OrganizationMemberResponse>> transferOwnership(
            @PathVariable UUID organizationId,
            @PathVariable UUID userId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(
                organizationMemberService.transferOwnership(organizationId, callerId, userId));
    }
}
