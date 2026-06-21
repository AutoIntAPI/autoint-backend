package io.autoint.controller.integration;

import io.autoint.dto.integration.GitHubAppInstallResponse;
import io.autoint.dto.integration.GitHubAppInstallUrlResponse;
import io.autoint.security.context.AuthenticatedUserContextService;
import io.autoint.service.integration.GitHubAppService;
import io.autoint.service.integration.GitHubAppService.InstallationContext;
import io.autoint.service.repo.GitHubAppRepoService;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/v1/github/app")
@RequiredArgsConstructor
public class GitHubAppController {

    private final GitHubAppService gitHubAppService;
    private final GitHubAppRepoService gitHubAppRepoService;
    private final AuthenticatedUserContextService authenticatedUserContextService;

    /**
     * Step 1 — Authenticated user initiates GitHub App installation for a project.
     * Redirects to GitHub's app install page with an opaque state token.
     */
    @GetMapping("/install")
    public ResponseEntity<Void> initiateInstall(@RequestParam UUID projectId) {
        String installUrl = buildInstallUrl(projectId);
        return ResponseEntity.status(302)
                .location(URI.create(installUrl))
                .build();
    }

    /**
     * Authenticated API variant for SPAs. The frontend calls this with a bearer
     * token, then redirects the browser directly to GitHub.
     */
    @GetMapping("/install-url")
    public ResponseEntity<GitHubAppInstallUrlResponse> getInstallUrl(@RequestParam UUID projectId) {
        return ResponseEntity.ok(GitHubAppInstallUrlResponse.builder()
                .installUrl(buildInstallUrl(projectId))
                .build());
    }

    private String buildInstallUrl(UUID projectId) {
        UUID userId = authenticatedUserContextService.getCurrentUserId();
        String state = gitHubAppService.generateInstallationTokenString(userId, projectId);
        return gitHubAppService.buildInstallUrl(state);
    }

    /**
     * Step 2 — GitHub redirects here after the user installs the app.
     * No Bearer token required — user identity is recovered from the state token.
     */
    @GetMapping("/callback")
    public ResponseEntity<GitHubAppInstallResponse> handleCallback(
            @RequestParam("installation_id") Long installationId,
            @RequestParam String state,
            @RequestParam(value = "setup_action", required = false) String setupAction,
            @RequestParam(value = "code", required = false) String code) {

        log.info("[GitHubApp] Callback received — installation_id={} setup_action={}", installationId, setupAction);

        InstallationContext ctx = gitHubAppService.validateInstallationTokenAndExtractUserProject(state);
        log.info("[GitHubApp] State resolved — userId={} projectId={}", ctx.user().getId(), ctx.project().getId());

        GitHubAppInstallResponse response = gitHubAppRepoService.installRepos(
                installationId,
                ctx.project().getId(),
                ctx.user().getId());

        log.info("[GitHubApp] Connected {} repos for installation {}", response.getConnectedRepos().size(), installationId);
        return ResponseEntity.ok(response);
    }
}
