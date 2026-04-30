package io.autoint.controller;

import io.autoint.model.dto.request.AddOrganizationMemberRequest;
import io.autoint.model.dto.request.MemberListParams;
import io.autoint.model.dto.request.UpdateOrganizationMemberRoleRequest;
import io.autoint.model.dto.response.OrganizationMemberSummaryResponse;
import io.autoint.model.dto.response.OrganizationMemberActionResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.OrganizationMemberService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/organizations/{organizationId}/members")
@Validated
public class OrganizationMemberController {

    private final OrganizationMemberService organizationMemberService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    public OrganizationMemberController(OrganizationMemberService organizationMemberService,
                                        AuthenticatedUserContextService authenticatedUserContextService) {
        this.organizationMemberService = organizationMemberService;
        this.authenticatedUserContextService = authenticatedUserContextService;
    }

    @GetMapping
    public ResponseEntity<List<OrganizationMemberSummaryResponse>> listOrganizationMembers(@PathVariable UUID organizationId,
                                                                                           @Valid @ModelAttribute MemberListParams params) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(organizationMemberService.listMembers(organizationId, userId, params));
    }

    @PostMapping
    public ResponseEntity<OrganizationMemberActionResponse> addOrganizationMember(@PathVariable UUID organizationId,
                                                                                  @Valid @RequestBody AddOrganizationMemberRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(organizationMemberService.addMember(organizationId, userId, request));
    }

    @PutMapping("/{userId}")
    public ResponseEntity<OrganizationMemberActionResponse> updateOrganizationMemberRole(@PathVariable UUID organizationId,
                                                                                         @PathVariable UUID userId,
                                                                                         @Valid @RequestBody UpdateOrganizationMemberRoleRequest request) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(organizationMemberService.updateMemberRole(organizationId, callerId, userId, request));
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> removeOrganizationMember(@PathVariable UUID organizationId,
                                                         @PathVariable UUID userId) {
        UUID callerId = authenticatedUserContextService.getCurrentUserId();
        organizationMemberService.removeMember(organizationId, callerId, userId);
        return ResponseEntity.noContent().build();
    }
}