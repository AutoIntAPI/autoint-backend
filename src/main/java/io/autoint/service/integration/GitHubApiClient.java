package io.autoint.service.integration;

import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import io.autoint.exception.NotFoundException;
import io.autoint.exception.UnauthorizedException;
import io.autoint.entity.Repo;

/**
 * Thin wrapper around the GitHub REST API.
 * Extracted as a dedicated {@code @Component} for testability and reuse.
 */
@Component
public class GitHubApiClient {

        private final RestClient restClient;
        private final GitHubAppService gitHubAppService;

        public GitHubApiClient(GitHubAppService gitHubAppService) {
                this.gitHubAppService = gitHubAppService;
                this.restClient = RestClient.builder()
                                .baseUrl("https://api.github.com")
                                .defaultHeader("Accept", "application/vnd.github+json")
                                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                                .build();
        }

        /**
         * Resolves the correct access token for a repo — uses GitHub App installation
         * token when the repo was connected via GitHub App, falls back to stored PAT
         * otherwise.
         */
        public String resolveToken(Repo repo) {
                if (repo.getGithubInstallation() != null) {
                        return gitHubAppService.getInstallationToken(
                                        repo.getGithubInstallation().getInstallationId());
                }
                return repo.getAccessToken();
        }

        // ── Records ───────────────────────────────────────────────────────────────

        public record RepoInfo(String name, String fullName, String defaultBranch, String htmlUrl) {
        }

        // ── Public API ────────────────────────────────────────────────────────────

        /**
         * Fetches basic metadata about a GitHub repository.
         *
         * @throws UnauthorizedException if the token is missing/invalid (401/403)
         * @throws NotFoundException     if the repository does not exist (404)
         */
        public RepoInfo fetchRepo(String fullName, String accessToken) {
                Map<String, Object> body = restClient.get()
                                .uri(uriBuilder -> uriBuilder.path("/repos/" + fullName).build(false))
                                .header("Authorization", "Bearer " + accessToken)
                                .retrieve()
                                .onStatus(
                                                status -> status.value() == 401 || status.value() == 403,
                                                (request, response) -> {
                                                        throw new UnauthorizedException(
                                                                        "GitHub access token is invalid or lacks access to repository: "
                                                                                        + fullName);
                                                })
                                .onStatus(
                                                status -> status.value() == 404,
                                                (request, response) -> {
                                                        throw new NotFoundException(
                                                                        "Repository not found on GitHub: " + fullName);
                                                })
                                .body(new ParameterizedTypeReference<>() {
                                });

                return new RepoInfo(
                                (String) body.get("name"),
                                (String) body.get("full_name"),
                                (String) body.get("default_branch"),
                                (String) body.get("html_url"));
        }

        /**
         * Installs a webhook on a GitHub repository. Swallows exceptions and logs them
         * so that a webhook-installation failure never prevents a repo from being
         * connected.
         */
        public void installWebhook(String fullName, String accessToken, String webhookUrl, String webhookSecret) {
                Map<String, Object> config = Map.of(
                                "url", webhookUrl,
                                "content_type", "json",
                                "secret", webhookSecret,
                                "insecure_ssl", "0");
                Map<String, Object> payload = Map.of(
                                "name", "web",
                                "active", true,
                                "events", List.of("pull_request"),
                                "config", config);

                restClient.post()
                                .uri("/repos/" + fullName + "/hooks")
                                .header("Authorization", "Bearer " + accessToken)
                                .header("Content-Type", "application/json")
                                .body(payload)
                                .retrieve()
                                .toBodilessEntity();
        }

        /**
         * Lists open pull requests for the given repository (up to 100).
         * Returns an empty list on any error so callers can treat PR sync as
         * best-effort.
         */

        public List<Map<String, Object>> listOpenPullRequests(String fullName, String accessToken) {
                List<Map<String, Object>> prs = restClient.get()
                                .uri("/repos/" + fullName + "/pulls?state=open&per_page=100")
                                .header("Authorization", "Bearer " + accessToken)
                                .retrieve()
                                .onStatus(
                                                status -> status.value() == 401 || status.value() == 403,
                                                (request, response) -> {
                                                        throw new UnauthorizedException(
                                                                        "GitHub token cannot list pull requests for repository: "
                                                                                        + fullName
                                                                                        + ". For GitHub App installs, grant the app Pull requests read permission and update the installation.");
                                                })
                                .onStatus(
                                                status -> status.value() == 404,
                                                (request, response) -> {
                                                        throw new NotFoundException(
                                                                        "Repository not found on GitHub while listing pull requests: "
                                                                                        + fullName);
                                                })
                                .body(new ParameterizedTypeReference<>() {
                                });
                return prs != null ? prs : List.of();
        }

        /**
         * Lists all repositories accessible by the given installation token.
         * GitHub paginates at 100; returns the first page (sufficient for typical
         * installs).
         */

        public List<RepoInfo> listInstallationRepos(String installationToken) {
                Map<String, Object> response = restClient.get()
                                .uri("/installation/repositories?per_page=100")
                                .header("Authorization", "Bearer " + installationToken)
                                .retrieve()
                                .body(new ParameterizedTypeReference<>() {
                                });

                if (response == null || !response.containsKey("repositories")) {
                        return List.of();
                }

                List<Map<String, Object>> repos = (List<Map<String, Object>>) response.get("repositories");
                return repos.stream()
                                .map(r -> new RepoInfo(
                                                (String) r.get("name"),
                                                (String) r.get("full_name"),
                                                (String) r.get("default_branch"),
                                                (String) r.get("html_url")))
                                .toList();
        }

        /**
         * Fetches account info (login, type) for a GitHub App installation.
         */

        public InstallationInfo fetchInstallationInfo(Long installationId, String appJwt) {
                Map<String, Object> body = restClient.get()
                                .uri("/app/installations/" + installationId)
                                .header("Authorization", "Bearer " + appJwt)
                                .retrieve()
                                .onStatus(
                                                status -> status.value() == 401 || status.value() == 403,
                                                (req, res) -> {
                                                        throw new UnauthorizedException(
                                                                        "GitHub App JWT rejected when fetching installation info — check app ID and private key");
                                                })
                                .onStatus(
                                                status -> status.value() == 404,
                                                (req, res) -> {
                                                        throw new NotFoundException(
                                                                        "GitHub App installation not found: "
                                                                                        + installationId);
                                                })
                                .body(new ParameterizedTypeReference<>() {
                                });

                if (body == null) {
                        throw new IllegalStateException(
                                        "Empty response from GitHub for installation: " + installationId);
                }
                Map<String, Object> account = (Map<String, Object>) body.get("account");
                if (account == null) {
                        throw new IllegalStateException(
                                        "No account field in GitHub installation response for: " + installationId);
                }
                return new InstallationInfo(
                                (String) account.get("login"),
                                (String) account.get("type"));
        }

        public record InstallationInfo(String accountLogin, String accountType) {
        }

}
