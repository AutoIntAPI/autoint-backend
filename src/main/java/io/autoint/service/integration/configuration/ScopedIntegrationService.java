package io.autoint.service.integration.configuration;

import io.autoint.dto.integration.EmailIntegrationRequest;
import io.autoint.dto.integration.IntegrationConfigResponse;
import io.autoint.dto.integration.SlackIntegrationRequest;
import io.autoint.dto.integration.TestIntegrationResponse;
import io.autoint.entity.IntegrationRecipient;
import io.autoint.entity.ScopedIntegrationConfig;
import io.autoint.enums.IntegrationScopeType;
import io.autoint.enums.IntegrationType;
import io.autoint.enums.OrganizationMemberRole;
import io.autoint.enums.ProjectRole;
import io.autoint.exception.BadRequestException;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.integration.ScopedIntegrationConfigRepository;
import io.autoint.repository.organization.OrganizationRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.service.integration.client.SlackService;
import io.autoint.service.integration.crypto.IntegrationSecretCipher;
import io.autoint.service.email.EmailService;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ScopedIntegrationService {

    private final ScopedIntegrationConfigRepository scopedIntegrationConfigRepository;
    private final OrganizationRepository organizationRepository;
    private final ProjectRepository projectRepository;
    private final AuthorizationService authorizationService;
    private final SlackService slackService;
    private final EmailService emailService;
    private final IntegrationSecretCipher integrationSecretCipher;

    public IntegrationConfigResponse getIntegration(IntegrationScopeType scopeType, UUID scopeId, UUID callerId, IntegrationType type) {
        authorize(scopeType, scopeId, callerId);
        return scopedIntegrationConfigRepository
                .findByScopeTypeAndScopeIdAndIntegrationType(scopeType, scopeId, type)
                .map(this::toResponse)
                .orElse(new IntegrationConfigResponse(type, scopeType, scopeId, false, null, List.of()));
    }

    @Transactional
    public IntegrationConfigResponse putSlack(
            IntegrationScopeType scopeType,
            UUID scopeId,
            UUID callerId,
            SlackIntegrationRequest request) {
        authorize(scopeType, scopeId, callerId);
        ScopedIntegrationConfig config = getOrCreate(scopeType, scopeId, IntegrationType.SLACK);
        config.setEnabled(Boolean.TRUE.equals(request.enabled()));
        String webhookUrl = slackService.normalizeAndValidateWebhookUrl(request.webhookUrl());
        config.setEncryptedSecret(integrationSecretCipher.encrypt(webhookUrl));
        config.getRecipients().clear();
        return toResponse(scopedIntegrationConfigRepository.save(config));
    }

    @Transactional
    public IntegrationConfigResponse putEmail(
            IntegrationScopeType scopeType,
            UUID scopeId,
            UUID callerId,
            EmailIntegrationRequest request) {
        authorize(scopeType, scopeId, callerId);
        ScopedIntegrationConfig config = getOrCreate(scopeType, scopeId, IntegrationType.EMAIL);
        config.setEnabled(Boolean.TRUE.equals(request.enabled()));
        config.setEncryptedSecret(null);
        config.getRecipients().clear();
        for (String recipient : normalizeRecipients(request.recipients())) {
            config.getRecipients().add(IntegrationRecipient.builder()
                    .integration(config)
                    .email(recipient)
                    .build());
        }
        return toResponse(scopedIntegrationConfigRepository.save(config));
    }

    @Transactional
    public void deleteIntegration(IntegrationScopeType scopeType, UUID scopeId, UUID callerId, IntegrationType type) {
        authorize(scopeType, scopeId, callerId);
        scopedIntegrationConfigRepository.deleteByScopeTypeAndScopeIdAndIntegrationType(scopeType, scopeId, type);
    }

    public TestIntegrationResponse testIntegration(
            IntegrationScopeType scopeType,
            UUID scopeId,
            UUID callerId,
            IntegrationType type) {
        IntegrationConfigResponse config = getIntegration(scopeType, scopeId, callerId, type);
        if (!config.enabled()) {
            throw new BadRequestException("No enabled integration configuration was found.");
        }

        if (type == IntegrationType.SLACK) {
            ScopedIntegrationConfig stored = scopedIntegrationConfigRepository
                    .findByScopeTypeAndScopeIdAndIntegrationType(scopeType, scopeId, type)
                    .orElseThrow(() -> new NotFoundException("Slack integration not found."));
            slackService.sendMessage(integrationSecretCipher.decrypt(stored.getEncryptedSecret()),
                    "AutoInt integration test. If you see this, it is working.");
        } else {
            for (String recipient : config.recipients()) {
                emailService.sendTestEmail(recipient);
            }
        }

        return TestIntegrationResponse.builder()
                .success(true)
                .message("Integration test sent successfully.")
                .build();
    }

    private ScopedIntegrationConfig getOrCreate(IntegrationScopeType scopeType, UUID scopeId, IntegrationType type) {
        return scopedIntegrationConfigRepository
                .findByScopeTypeAndScopeIdAndIntegrationType(scopeType, scopeId, type)
                .orElseGet(() -> ScopedIntegrationConfig.builder()
                        .scopeType(scopeType)
                        .scopeId(scopeId)
                        .integrationType(type)
                        .enabled(true)
                        .build());
    }

    private void authorize(IntegrationScopeType scopeType, UUID scopeId, UUID callerId) {
        switch (scopeType) {
            case USER -> authorizationService.requireSelf(scopeId, callerId);
            case ORGANIZATION -> {
                if (!organizationRepository.existsById(scopeId)) {
                    throw new NotFoundException("Organization not found: " + scopeId);
                }
                authorizationService.requireRole(callerId, scopeId, OrganizationMemberRole.OWNER, OrganizationMemberRole.ADMIN);
            }
            case PROJECT -> {
                if (!projectRepository.existsById(scopeId)) {
                    throw new NotFoundException("Project not found: " + scopeId);
                }
                authorizationService.requireRole(callerId, scopeId, ProjectRole.OWNER, ProjectRole.ADMIN);
            }
        }
    }

    private IntegrationConfigResponse toResponse(ScopedIntegrationConfig config) {
        return new IntegrationConfigResponse(
                config.getIntegrationType(),
                config.getScopeType(),
                config.getScopeId(),
                config.isEnabled(),
                config.getIntegrationType() == IntegrationType.SLACK
                        ? maskWebhook(integrationSecretCipher.decrypt(config.getEncryptedSecret()))
                        : null,
                config.getRecipients().stream().map(IntegrationRecipient::getEmail).toList());
    }

    private List<String> normalizeRecipients(List<String> recipients) {
        if (recipients == null || recipients.isEmpty()) {
            throw new BadRequestException("At least one recipient is required.");
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String recipient : recipients) {
            if (recipient != null && !recipient.isBlank()) {
                unique.add(recipient.trim().toLowerCase(Locale.ROOT));
            }
        }
        if (unique.isEmpty()) {
            throw new BadRequestException("At least one valid recipient is required.");
        }
        return new ArrayList<>(unique);
    }

    private String maskWebhook(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        int lastSlash = url.lastIndexOf('/');
        return lastSlash < 0 ? "***" : url.substring(0, lastSlash + 1) + "***";
    }
}
