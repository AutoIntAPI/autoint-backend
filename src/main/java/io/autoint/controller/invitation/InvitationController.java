package io.autoint.controller.invitation;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.autoint.dto.invitation.AcceptInvitationResponse;
import io.autoint.dto.invitation.InvitationDetailResponse;
import io.autoint.dto.invitation.InvitationResponse;
import io.autoint.dto.invitation.InvitationTokenRequest;
import io.autoint.dto.invitation.InviteUserRequest;
import io.autoint.dto.shared.MessageResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.invitation.InvitationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@Validated
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class InvitationController {

    private final InvitationService invitationService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    // Send an invitation to join a project
    @PostMapping("/projects/{projectId}/invitations")
    public ResponseEntity<InvitationResponse> inviteProjectUser(@PathVariable UUID projectId,
            @Valid @RequestBody InviteUserRequest request) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invitationService.inviteProjectUser(callerId, projectId, request));
    }

    @PostMapping("/organizations/{organizationId}/invitations")
    public ResponseEntity<InvitationResponse> inviteOrganizationUser(@PathVariable UUID organizationId,
            @Valid @RequestBody InviteUserRequest request) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invitationService.inviteOrganizationUser(callerId, organizationId, request));
    }

    // List pending invitations for a project
    @GetMapping("/projects/{projectId}/invitations")
    public ResponseEntity<List<InvitationResponse>> listPendingInvitations(@PathVariable UUID projectId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(invitationService.listPendingInvitations(callerId, projectId));
    }

    @GetMapping("/organizations/{organizationId}/invitations")
    public ResponseEntity<List<InvitationResponse>> listPendingOrganizationInvitations(
            @PathVariable UUID organizationId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(invitationService.listPendingOrganizationInvitations(callerId, organizationId));
    }

    // Get a specific invitation
    @GetMapping("/projects/{projectId}/invitations/{invitationId}")
    public ResponseEntity<InvitationDetailResponse> getProjectInvitationById(@PathVariable UUID projectId,
            @PathVariable UUID invitationId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(invitationService.getProjectInvitationById(callerId, projectId, invitationId));
    }

    @GetMapping("/organizations/{organizationId}/invitations/{invitationId}")
    public ResponseEntity<InvitationDetailResponse> getOrganizationInvitationById(@PathVariable UUID organizationId,
            @PathVariable UUID invitationId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity
                .ok(invitationService.getOrganizationInvitationById(callerId, organizationId, invitationId));
    }

    @DeleteMapping("/projects/{projectId}/invitations/{invitationId}")
    public ResponseEntity<MessageResponse> revokeProjectInvitation(@PathVariable UUID projectId,
            @PathVariable UUID invitationId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        invitationService.revokeProjectInvitation(callerId, projectId, invitationId);
        return ResponseEntity.ok(MessageResponse.builder().message("Invitation revoked successfully.").build());
    }

    @DeleteMapping("/organizations/{organizationId}/invitations/{invitationId}")
    public ResponseEntity<MessageResponse> revokeOrganizationInvitation(@PathVariable UUID organizationId,
            @PathVariable UUID invitationId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        invitationService.revokeOrganizationInvitation(callerId, organizationId, invitationId);
        return ResponseEntity.ok(MessageResponse.builder().message("Invitation revoked successfully.").build());
    }

    @PostMapping("/projects/{projectId}/invitations/{invitationId}/resend")
    public ResponseEntity<InvitationResponse> resendProjectInvitation(@PathVariable UUID projectId,
            @PathVariable UUID invitationId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(invitationService.resendProjectInvitation(callerId, projectId, invitationId));
    }

    @PostMapping("/organizations/{organizationId}/invitations/{invitationId}/resend")
    public ResponseEntity<InvitationResponse> resendOrganizationInvitation(@PathVariable UUID organizationId,
            @PathVariable UUID invitationId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity
                .ok(invitationService.resendOrganizationInvitation(callerId, organizationId, invitationId));
    }

    // Step 1 — Validate invitation token (public, no auth required)
    // Frontend uses the response to decide: redirect to /login or /register
    @PostMapping("/invitations/{invitationId}/validate")
    public ResponseEntity<InvitationDetailResponse> validateInvitation(
            @PathVariable UUID invitationId,
            @Valid @RequestBody InvitationTokenRequest request) {
        return ResponseEntity.ok(invitationService.validateInvitation(invitationId, request.token()));
    }

    // Step 2 — Apply invitation (authenticated)
    // Called after the user has logged in or registered
    @PostMapping("/invitations/{invitationId}/apply")
    public ResponseEntity<AcceptInvitationResponse> applyInvitation(
            @PathVariable UUID invitationId,
            @Valid @RequestBody InvitationTokenRequest request) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(invitationService.applyInvitation(invitationId, request.token(), callerId));
    }
}
