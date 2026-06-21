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
    public ResponseEntity<InvitationResponse> inviteUser(@PathVariable UUID projectId,
            @Valid @RequestBody InviteUserRequest request) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invitationService.inviteUser(callerId, projectId, request));
    }

    // List pending invitations for a project
    @GetMapping("/projects/{projectId}/invitations")
    public ResponseEntity<List<InvitationResponse>> listPendingInvitations(@PathVariable UUID projectId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(invitationService.listPendingInvitations(callerId, projectId));
    }

    // Get a specific invitation
    @GetMapping("/projects/{projectId}/invitations/{invitationId}")
    public ResponseEntity<InvitationDetailResponse> getInvitationById(@PathVariable UUID invitationId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(invitationService.getInvitationById(callerId, invitationId));
    }

    @DeleteMapping("/projects/{projectId}/invitations/{invitationId}")
    public ResponseEntity<MessageResponse> revokeInvitation(@PathVariable UUID invitationId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        invitationService.revokeInvitation(callerId, invitationId);
        return ResponseEntity.ok(MessageResponse.builder().message("Invitation revoked successfully.").build());
    }

    @PostMapping("/projects/{projectId}/invitations/{invitationId}/resend")
    public ResponseEntity<InvitationResponse> resendInvitation(@PathVariable UUID invitationId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(invitationService.resendInvitation(callerId, invitationId));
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
