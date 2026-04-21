package io.autoint.controller;

import io.autoint.constant.UserConstants;
import io.autoint.model.dto.request.AcceptInvitationRequest;
import io.autoint.model.dto.request.InviteUserRequest;
import io.autoint.model.dto.response.AcceptInvitationResponse;
import io.autoint.model.dto.response.InvitationDetailResponse;
import io.autoint.model.dto.response.InvitationResponse;
import io.autoint.model.dto.response.PagedResponse;
import io.autoint.service.InvitationService;
import jakarta.validation.Valid;

import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users")
@Validated
public class InvitationController {

    private final InvitationService invitationService;

    public InvitationController(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    @PostMapping("/invite")
    public ResponseEntity<InvitationResponse> inviteUser(@RequestHeader("X-User-Id") UUID adminId,
                                                         @Valid @RequestBody InviteUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(invitationService.inviteUser(adminId, request));
    }

    @GetMapping("/invitations")
    public ResponseEntity<PagedResponse<InvitationResponse>> listPendingInvitations(
            @RequestHeader("X-Org-Id") UUID orgId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        int normalizedPageSize = Math.min(Math.max(pageSize, 1), UserConstants.MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(Math.max(page, 0), normalizedPageSize);
        return ResponseEntity.ok(invitationService.listPendingInvitations(orgId, pageable));
    }

    @GetMapping("/invitations/{invitationId}")
    public ResponseEntity<InvitationDetailResponse> getInvitationById(@PathVariable UUID invitationId) {
        return ResponseEntity.ok(invitationService.getInvitationById(invitationId));
    }

    @DeleteMapping("/invitations/{invitationId}")
    public ResponseEntity<Void> revokeInvitation(@RequestHeader("X-User-Id") UUID adminId,
                                                 @PathVariable UUID invitationId) {
        invitationService.revokeInvitation(adminId, invitationId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/invitations/{invitationId}/resend")
    public ResponseEntity<InvitationResponse> resendInvitation(@RequestHeader("X-User-Id") UUID adminId,
                                                               @PathVariable UUID invitationId) {
        return ResponseEntity.ok(invitationService.resendInvitation(adminId, invitationId));
    }

    @PostMapping("/invitations/{invitationId}/accept")
    public ResponseEntity<AcceptInvitationResponse> acceptInvitation(@PathVariable UUID invitationId,
                                                                     @Valid @RequestBody AcceptInvitationRequest request) {
        return ResponseEntity.ok(invitationService.acceptInvitation(invitationId, request));
    }
}
