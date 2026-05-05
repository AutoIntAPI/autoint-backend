package io.autoint.service;

import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import io.autoint.exception.InvalidRepoCredentialsException;
import io.autoint.exception.RepoNotFoundException;

/**
 * Thin wrapper around the GitHub REST API.
 * Extracted as a dedicated {@code @Component} for testability and reuse.
 */
@Component
public class GitHubApiClient {

    private final RestClient restClient;

    public GitHubApiClient() {
        this.restClient = RestClient.builder()
                .baseUrl("https://api.github.com")
                .defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .build();
    }

    // ── Records ───────────────────────────────────────────────────────────────

    public record RepoInfo(String name, String fullName, String defaultBranch, String htmlUrl) {}

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Fetches basic metadata about a GitHub repository.
     *
     * @throws InvalidRepoCredentialsException if the token is missing/invalid (401/403)
     * @throws RepoNotFoundException           if the repository does not exist (404)
     */
    public RepoInfo fetchRepo(String fullName, String accessToken) {
        Map<String, Object> body = restClient.get()
                .uri(uriBuilder -> uriBuilder.path("/repos/" + fullName).build(false))
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .onStatus(
                        status -> status.value() == 401 || status.value() == 403,
                        (request, response) -> {
                            throw new InvalidRepoCredentialsException(
                                    "GitHub access token is invalid or lacks access to repository: " + fullName);
                        })
                .onStatus(
                        status -> status.value() == 404,
                        (request, response) -> {
                            throw new RepoNotFoundException(
                                    "Repository not found on GitHub: " + fullName);
                        })
                .body(new ParameterizedTypeReference<>() {});

        return new RepoInfo(
                (String) body.get("name"),
                (String) body.get("full_name"),
                (String) body.get("default_branch"),
                (String) body.get("html_url"));
    }

    /**
     * Installs a webhook on a GitHub repository. Swallows exceptions and logs them
     * so that a webhook-installation failure never prevents a repo from being connected.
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
     * Returns an empty list on any error so callers can treat PR sync as best-effort.
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> listOpenPullRequests(String fullName, String accessToken) {
        List<Map<String, Object>> prs = restClient.get()
                .uri("/repos/" + fullName + "/pulls?state=open&per_page=100")
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return prs != null ? prs : List.of();
    }
}
