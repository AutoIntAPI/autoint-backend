package io.autoint.controller.organization;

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

import io.autoint.dto.organization.CreateOrganizationRequest;
import io.autoint.dto.organization.DeleteOrganizationRequest;
import io.autoint.dto.organization.OrgListParams;
import io.autoint.dto.organization.OrganizationDetailResponse;
import io.autoint.dto.organization.OrganizationSummaryResponse;
import io.autoint.dto.organization.UpdateOrganizationRequest;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.organization.OrganizationService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;

@RestController
@RequestMapping("/api/v1/organizations")
@Validated
@AllArgsConstructor
public class OrganizationController {

    private final OrganizationService organizationService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    @GetMapping
    public ResponseEntity<List<OrganizationSummaryResponse>> listMyOrganizations(
            @Valid @ModelAttribute OrgListParams params) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(organizationService.listMyOrganizations(userId, params));
    }

    @PostMapping
    public ResponseEntity<OrganizationDetailResponse> createOrganization(
            @Valid @RequestBody CreateOrganizationRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED).body(organizationService.createOrganization(userId, request));
    }

    @GetMapping("/{organizationId}")
    public ResponseEntity<OrganizationDetailResponse> getOrganization(@PathVariable UUID organizationId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(organizationService.getOrganization(organizationId, userId));
    }

    @PatchMapping("/{organizationId}")
    public ResponseEntity<OrganizationDetailResponse> updateOrganization(@PathVariable UUID organizationId,
            @Valid @RequestBody UpdateOrganizationRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        return ResponseEntity.ok(organizationService.updateOrganization(organizationId, userId, request));
    }

    @PostMapping("/{organizationId}/deletion")
    public ResponseEntity<io.autoint.dto.shared.MessageResponse> deleteOrganization(@PathVariable UUID organizationId,
            @Valid @RequestBody DeleteOrganizationRequest request) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        organizationService.deleteOrganization(organizationId, userId, request);
        return ResponseEntity.ok(io.autoint.dto.shared.MessageResponse.builder()
                .message("Organization deleted successfully.")
                .build());
    }

}
