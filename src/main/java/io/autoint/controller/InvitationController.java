// add authorization as pre-authorize for all controller or each endpoint

package io.autoint.controller;

import io.autoint.model.dto.request.AcceptInvitationRequest;
import io.autoint.model.dto.request.InviteUserRequest;
import io.autoint.model.dto.response.AcceptInvitationResponse;
import io.autoint.model.dto.response.InvitationDetailResponse;
import io.autoint.model.dto.response.InvitationResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.InvitationService;
import jakarta.validation.Valid;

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

@RestController
@RequestMapping("/users")
@Validated
public class InvitationController {

    private final InvitationService invitationService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    public InvitationController(InvitationService invitationService,
                                AuthenticatedUserContextService authenticatedUserContextService) {
        this.invitationService = invitationService;
        this.authenticatedUserContextService = authenticatedUserContextService;
    }

    @PostMapping("/invite")
    public ResponseEntity<InvitationResponse> inviteUser(@Valid @RequestBody InviteUserRequest request) {
        UUID adminId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED).body(invitationService.inviteUser(adminId, request));
    }

    @GetMapping("/invitations")
    public ResponseEntity<List<InvitationResponse>> listPendingInvitations() {
        UUID orgId = authenticatedUserContextService.getCurrentOrganizationId();
        return ResponseEntity.ok(invitationService.listPendingInvitations(orgId));
    }

    @GetMapping("/invitations/{invitationId}")
    public ResponseEntity<InvitationDetailResponse> getInvitationById(@PathVariable UUID invitationId) {
        return ResponseEntity.ok(invitationService.getInvitationById(invitationId));
    }

    @DeleteMapping("/invitations/{invitationId}")
    public ResponseEntity<Void> revokeInvitation(@PathVariable UUID invitationId) {
        UUID adminId = authenticatedUserContextService.getCurrentUserId();
        invitationService.revokeInvitation(adminId, invitationId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/invitations/{invitationId}/resend")
    public ResponseEntity<InvitationResponse> resendInvitation(@PathVariable UUID invitationId) {
        UUID adminId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(invitationService.resendInvitation(adminId, invitationId));
    }

    @PostMapping("/invitations/{invitationId}/accept")
    public ResponseEntity<AcceptInvitationResponse> acceptInvitation(@PathVariable UUID invitationId,
                                                                     @Valid @RequestBody AcceptInvitationRequest request) {
        return ResponseEntity.ok(invitationService.acceptInvitation(invitationId, request));
    }
}
