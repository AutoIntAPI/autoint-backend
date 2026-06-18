package io.autoint.service.integration;

import java.security.interfaces.RSAPrivateKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import io.autoint.config.GitHubAppProperties;
import io.autoint.enums.TokenType;
import io.autoint.exception.UnauthorizedException;
import io.autoint.entity.GitHubInstallationToken;
import io.autoint.entity.Project;
import io.autoint.entity.User;
import io.autoint.repository.repo.GitHubInstallationTokenRepository;
import io.autoint.security.context.AuthorizationService;
import io.autoint.security.jwt.JwtService;
import io.autoint.service.project.ProjectService;
import io.autoint.service.user.UserService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class GitHubAppService {

    private final JwtService jwtService;
    private static final int TOKEN_REFRESH_BUFFER_SECONDS = 300; // refresh 5 min before expiry

    private final GitHubAppProperties props;
    private final RestClient restClient;
    private final UserService userService;
    private final ProjectService projectService;
    private final AuthorizationService authorizationService;
    private final GitHubInstallationTokenRepository tokenRepository;
    private final RSAPrivateKey privateKey;

    public record InstallationContext(
            User user,
            Project project) {
    }

    public record DelegatedGitHubToken(
            Long installationId,
            String accessToken,
            Instant expiresAt) {
    }

    private record CachedToken(String token, Instant expiresAt) {
        boolean isValid() {
            return Instant.now().isBefore(expiresAt.minusSeconds(TOKEN_REFRESH_BUFFER_SECONDS));
        }
    }

    public GitHubAppService(
            GitHubAppProperties props,
            JwtService jwtService,
            UserService userService,
            ProjectService projectService,
            AuthorizationService authorizationService,
            GitHubInstallationTokenRepository tokenRepository) {
        this.props = props;
        this.restClient = RestClient.builder()
                .baseUrl("https://api.github.com")
                .defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .build();
        this.jwtService = jwtService;
        this.userService = userService;
        this.projectService = projectService;
        this.authorizationService = authorizationService;
        this.tokenRepository = tokenRepository;
        try {
            this.privateKey = RsaKeyConverters.pkcs8().convert(props.getPrivateKey().getInputStream());
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse GitHub App private key", e);
        }
    }

    // ── GitHub App JWT ────────────────────────────────────────────────────────

    public String generateAppJwt() {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(props.getAppId())
                .issuedAt(Date.from(now.minusSeconds(60))) // 60s clock skew buffer
                .expiration(Date.from(now.plusSeconds(540))) // 9 min (max is 10)
                .signWith(privateKey, Jwts.SIG.RS256)
                .compact();
    }

    // ── Installation token ────────────────────────────────────────────────────

    public String getInstallationToken(Long installationId) {
        CachedToken cached = getCachedTokenFromDb(installationId);
        if (cached != null && cached.isValid()) {
            return cached.token();
        }
        return mintAndCacheToken(installationId);
    }

    public DelegatedGitHubToken getDelegatedInstallationToken(Long installationId) {
        String token = getInstallationToken(installationId);
        Instant expiresAt = tokenRepository.findByInstallationId(installationId)
                .map(GitHubInstallationToken::getExpiresAt)
                .orElse(Instant.now().plusSeconds(3600));
        return new DelegatedGitHubToken(installationId, token, expiresAt);
    }

    public DelegatedGitHubToken getDelegatedInstallationToken(Long installationId, Duration minimumValidity) {
        CachedToken cached = getCachedTokenFromDb(installationId);
        if (cached != null && hasMinimumValidity(cached.expiresAt(), minimumValidity)) {
            return new DelegatedGitHubToken(installationId, cached.token(), cached.expiresAt());
        }

        return refreshDelegatedInstallationToken(installationId);
    }

    public DelegatedGitHubToken refreshDelegatedInstallationToken(Long installationId) {
        String token = mintAndCacheToken(installationId);
        Instant expiresAt = tokenRepository.findByInstallationId(installationId)
                .map(GitHubInstallationToken::getExpiresAt)
                .orElse(Instant.now().plusSeconds(3600));
        return new DelegatedGitHubToken(installationId, token, expiresAt);
    }

    private boolean hasMinimumValidity(Instant expiresAt, Duration minimumValidity) {
        if (expiresAt == null || minimumValidity == null) {
            return false;
        }
        return Instant.now().plus(minimumValidity).isBefore(expiresAt);
    }

    private String mintAndCacheToken(Long installationId) {
        String jwt = generateAppJwt();

        Map<String, Object> response = restClient.post()
                .uri("/app/installations/" + installationId + "/access_tokens")
                .header("Authorization", "Bearer " + jwt)
                .retrieve()
                .onStatus(
                        status -> status.value() == 401 || status.value() == 403,
                        (req, res) -> {
                            throw new UnauthorizedException(
                                    "GitHub App JWT rejected — check app ID and private key");
                        })
                .body(new ParameterizedTypeReference<>() {
                });

        if (response == null || !response.containsKey("token")) {
            throw new IllegalStateException("GitHub returned empty token response for installation " + installationId);
        }

        String token = (String) response.get("token");
        String expiresAtStr = (String) response.get("expires_at");
        Instant expiresAt = expiresAtStr != null
                ? Instant.parse(expiresAtStr)
                : Instant.now().plusSeconds(3600);

        cacheTokenInDb(installationId, token, expiresAt);
        log.debug("Minted new installation token for installation {}, expires at {}", installationId, expiresAt);
        return token;
    }

    private CachedToken getCachedTokenFromDb(Long installationId) {
        try {
            return tokenRepository.findByInstallationId(installationId)
                    .map(row -> new CachedToken(row.getAccessToken(), row.getExpiresAt()))
                    .orElse(null);
        } catch (Exception e) {
            log.warn("Failed to read GitHub installation token from DB for installation {}: {}",
                    installationId, e.getMessage());
            return null;
        }
    }

    private void cacheTokenInDb(Long installationId, String token, Instant expiresAt) {
        try {
            GitHubInstallationToken row = tokenRepository.findByInstallationId(installationId)
                    .orElseGet(() -> GitHubInstallationToken.builder().installationId(installationId).build());
            row.setAccessToken(token);
            row.setExpiresAt(expiresAt);
            tokenRepository.save(row);
        } catch (Exception e) {
            log.warn("Failed to cache GitHub installation token in DB for installation {}: {}",
                    installationId, e.getMessage());
        }
    }

    public String generateInstallationTokenString(UUID userId, UUID projectId) {
        int expiryTimeInS = 15 * 60;
        Map<String, String> claims = Map.of(
                "tokenType", TokenType.GITHUB_INSTALLATION.name(),
                "projectId", projectId.toString());
        return jwtService.generateToken(userId.toString(), expiryTimeInS, claims);
    }

    public InstallationContext validateInstallationTokenAndExtractUserProject(String token) {
        Claims claims = jwtService.extractAllClaims(token);
        UUID projectId = UUID.fromString(claims.get("projectId", String.class));
        UUID userId = UUID.fromString(claims.getSubject());
        User user = userService.findUserById(userId);
        Project project = projectService.findProject(projectId);
        return new InstallationContext(user, project);
    }

    // ── Install URL ───────────────────────────────────────────────────────────

    public String buildInstallUrl(String state) {
        return "https://github.com/apps/" + props.getAppSlug() + "/installations/new?state=" + state;
    }

}
