package io.autoint.service.integration.client;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import io.autoint.exception.NotFoundException;
import io.autoint.exception.UnauthorizedException;

@Component
public class GitHubApiClient {

        private final RestClient githubRestClient;
        public GitHubApiClient(
                        @Qualifier("githubRestClient") RestClient githubRestClient) {
                this.githubRestClient = githubRestClient;
        }

        // ── Records ───────────────────────────────────────────────────────────────

        public record RepoInfo(String name, String fullName, String defaultBranch, String htmlUrl) {
        }

        public record PullRequestInfo(String title, String baseBranch, String headBranch,
                        String headSha, String statusesUrl, String diffUrl, String diffContent,
                        boolean isDraft, String userLogin, String userHtmlUrl) {
        }

        public record GitHubComment(String userLogin, String userHtmlUrl, String userAvatarUrl, String body, java.time.Instant createdAt) {
        }

        public record RepoWebhook(Long id, String url) {
        }

        // ── Public API ────────────────────────────────────────────────────────────

        /**
         * Fetches basic metadata about a GitHub repository.
         *
         * @throws UnauthorizedException if the token is missing/invalid (401/403)
         * @throws NotFoundException     if the repository does not exist (404)
         */
        public RepoInfo fetchRepo(String fullName, String accessToken) {
                Map<String, Object> body = applyAuthorization(
                                githubRestClient.get()
                                                .uri(uriBuilder -> uriBuilder.path("/repos/" + fullName).build(false)),
                                accessToken)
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
         * Installs a webhook on a GitHub repository.
         */
        public void installWebhook(String fullName, String accessToken, String webhookUrl, String webhookSecret) {
                githubRestClient.post()
                                .uri("/repos/" + fullName + "/hooks")
                                .header("Authorization", "Bearer " + accessToken)
                                .header("Content-Type", "application/json")
                                .body(webhookPayload(webhookUrl, webhookSecret))
                                .retrieve()
                                .toBodilessEntity();
        }

        public List<RepoWebhook> listWebhooks(String fullName, String accessToken) {
                List<Map<String, Object>> hooks = githubRestClient.get()
                                .uri("/repos/" + fullName + "/hooks")
                                .header("Authorization", "Bearer " + accessToken)
                                .retrieve()
                                .body(new ParameterizedTypeReference<>() {
                                });
                if (hooks == null) {
                        return List.of();
                }
                return hooks.stream()
                                .map(this::toRepoWebhook)
                                .filter(Objects::nonNull)
                                .toList();
        }

        public RepoWebhook findWebhookByUrl(String fullName, String accessToken, String webhookUrl) {
                return listWebhooks(fullName, accessToken).stream()
                                .filter(hook -> webhookUrl.equals(hook.url()))
                                .findFirst()
                                .orElse(null);
        }

        public void updateWebhook(
                        String fullName,
                        String accessToken,
                        Long hookId,
                        String webhookUrl,
                        String webhookSecret) {
                githubRestClient.patch()
                                .uri("/repos/" + fullName + "/hooks/" + hookId)
                                .header("Authorization", "Bearer " + accessToken)
                                .header("Content-Type", "application/json")
                                .body(webhookPayload(webhookUrl, webhookSecret))
                                .retrieve()
                                .toBodilessEntity();
        }

        /**
         * Lists all pull requests for the given repository (up to 100).
         * Returns an empty list on any error so callers can treat PR sync as
         * best-effort.
         */

        public List<Map<String, Object>> listPullRequests(String fullName, String accessToken) {
                List<Map<String, Object>> prs = applyAuthorization(
                                githubRestClient.get()
                                                .uri("/repos/" + fullName + "/pulls?state=all"),
                                accessToken)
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

        public PullRequestInfo fetchPullRequestMetadata(String fullName, int prNumber, String accessToken) {
                Map<String, Object> body = applyAuthorization(
                                githubRestClient.get()
                                                .uri("/repos/" + fullName + "/pulls/" + prNumber),
                                accessToken)
                                .retrieve()
                                .body(new ParameterizedTypeReference<>() {
                                });
                if (body == null) {
                        throw new NotFoundException("Pull request not found on GitHub: " + fullName + "#" + prNumber);
                }
                Map<String, Object> base = (Map<String, Object>) body.get("base");
                Map<String, Object> head = (Map<String, Object>) body.get("head");
                Map<String, Object> user = (Map<String, Object>) body.get("user");
                String sha = (String) head.get("sha");
                boolean isDraft = Boolean.TRUE.equals(body.get("draft"));
                String userLogin = user != null ? (String) user.get("login") : null;
                String userHtmlUrl = user != null ? (String) user.get("html_url") : null;
                return new PullRequestInfo(
                                (String) body.get("title"),
                                (String) base.get("ref"),
                                (String) head.get("ref"),
                                sha,
                                "https://api.github.com/repos/" + fullName + "/statuses/" + sha,
                                (String) body.get("diff_url"),
                                null,
                                isDraft,
                                userLogin,
                                userHtmlUrl);
        }

        public List<GitHubComment> fetchPullRequestComments(String fullName, int prNumber, String accessToken) {
                List<Map<String, Object>> comments = applyAuthorization(
                                githubRestClient.get()
                                                .uri("/repos/" + fullName + "/issues/" + prNumber + "/comments"),
                                accessToken)
                                .retrieve()
                                .body(new org.springframework.core.ParameterizedTypeReference<>() {
                                });
                if (comments == null) {
                        return List.of();
                }
                return comments.stream().map(c -> {
                        Map<String, Object> user = (Map<String, Object>) c.get("user");
                        return new GitHubComment(
                                        user != null ? (String) user.get("login") : "Unknown",
                                        user != null ? (String) user.get("html_url") : null,
                                        user != null ? (String) user.get("avatar_url") : null,
                                        (String) c.get("body"),
                                        java.time.Instant.parse((String) c.get("created_at")));
                }).toList();
        }

        /**
         * Lists all repositories accessible by the given installation token.
         * GitHub paginates at 100; returns the first page (sufficient for typical
         * installs).
         */

        public List<RepoInfo> listInstallationRepos(String installationToken) {
                Map<String, Object> response = githubRestClient.get()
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
                Map<String, Object> body = githubRestClient.get()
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

        private RepoWebhook toRepoWebhook(Map<String, Object> hook) {
                if (hook == null) {
                        return null;
                }
                Object id = hook.get("id");
                Map<String, Object> config = (Map<String, Object>) hook.get("config");
                if (!(id instanceof Number hookId) || config == null) {
                        return null;
                }
                String url = (String) config.get("url");
                if (url == null || url.isBlank()) {
                        return null;
                }
                return new RepoWebhook(hookId.longValue(), url);
        }

        private Map<String, Object> webhookPayload(String webhookUrl, String webhookSecret) {
                Map<String, Object> config = Map.of(
                                "url", webhookUrl,
                                "content_type", "json",
                                "secret", webhookSecret,
                                "insecure_ssl", "0");

                return Map.of(
                                "name", "web",
                                "active", true,
                                "events", List.of("pull_request"),
                                "config", config);
        }

        private RestClient.RequestHeadersSpec<?> applyAuthorization(
                        RestClient.RequestHeadersSpec<?> spec,
                        String accessToken) {
                if (accessToken == null || accessToken.isBlank()) {
                        return spec;
                }
                return spec.header("Authorization", "Bearer " + accessToken.trim());
        }

        public record InstallationInfo(String accountLogin, String accountType) {
        }

}
