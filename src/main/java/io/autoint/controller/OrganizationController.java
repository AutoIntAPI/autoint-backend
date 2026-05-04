package io.autoint.controller;

import io.autoint.enums.ProjectRole;
import io.autoint.model.dto.request.CreateOrganizationRequest;
import io.autoint.model.dto.request.DeleteOrganizationRequest;
import io.autoint.model.dto.request.OrgListParams;
import io.autoint.model.dto.request.UpdateOrganizationRequest;
import io.autoint.model.dto.response.OrganizationDetailResponse;
import io.autoint.model.dto.response.OrganizationSummaryResponse;
import io.autoint.repository.OrganizationRepository;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.OrganizationService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/organizations")
@Validated
public class OrganizationController {

    private final OrganizationService organizationService;
    private final AuthenticatedUserContextService authenticatedUserContextService;
    private final AuthorizationService authorizationService;
    private final OrganizationRepository organizationRepository;

    public OrganizationController(OrganizationService organizationService,
                                  AuthenticatedUserContextService authenticatedUserContextService,
                                  AuthorizationService authorizationService,
                                  OrganizationRepository organizationRepository) {
        this.organizationService = organizationService;
        this.authenticatedUserContextService = authenticatedUserContextService;
        this.authorizationService = authorizationService;
        this.organizationRepository = organizationRepository;
    }

    @GetMapping
    public ResponseEntity<List<OrganizationSummaryResponse>> listMyOrganizations(@Valid @ModelAttribute OrgListParams params) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(organizationService.listMyOrganizations(userId, params));
    }

    @PostMapping
    public ResponseEntity<OrganizationDetailResponse> createOrganization(@Valid @RequestBody CreateOrganizationRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED).body(organizationService.createOrganization(userId, request));
    }

    @GetMapping("/{organizationId}")
    public ResponseEntity<OrganizationDetailResponse> getOrganization(@PathVariable UUID organizationId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        // Allow the org creator to get their own org even before they have a project
        boolean isOrgCreator = isOrgCreator(organizationId, userId);
        if (!isOrgCreator) {
            authorizationService.requireOrgMembership(organizationId, userId);
        }
        return ResponseEntity.ok(organizationService.getOrganization(organizationId, userId));
    }

    @PatchMapping("/{organizationId}")
    public ResponseEntity<OrganizationDetailResponse> updateOrganization(@PathVariable UUID organizationId,
                                                                         @Valid @RequestBody UpdateOrganizationRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        // Org creator can always update; otherwise requires PROJECT_ADMIN+ in any project in this org
        if (!isOrgCreator(organizationId, userId)) {
            authorizationService.requireOrgRole(organizationId, userId, ProjectRole.PROJECT_ADMIN, ProjectRole.PROJECT_OWNER);
        }
        return ResponseEntity.ok(organizationService.updateOrganization(organizationId, userId, request));
    }

    @PostMapping("/{organizationId}/delete")
    public ResponseEntity<Void> deleteOrganization(@PathVariable UUID organizationId,
                                                   @Valid @RequestBody DeleteOrganizationRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        // Org creator can always delete; otherwise requires PROJECT_OWNER in any project in this org
        if (!isOrgCreator(organizationId, userId)) {
            authorizationService.requireOrgRole(organizationId, userId, ProjectRole.PROJECT_OWNER);
        }
        organizationService.deleteOrganization(organizationId, userId, request);
        return ResponseEntity.noContent().build();
    }

    private boolean isOrgCreator(UUID organizationId, UUID userId) {
        return organizationRepository.findById(organizationId)
                .map(org -> userId.equals(org.getCreatedBy()))
                .orElse(false);
    }
}
