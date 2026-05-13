package io.autoint.service;

import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import io.autoint.configuration.GitHubAppProperties;
import io.autoint.enums.TokenType;
import io.autoint.exception.UnauthorizedException;
import io.autoint.model.entity.Project;
import io.autoint.model.entity.User;
import io.autoint.security.context.AuthorizationService;
import io.autoint.security.jwt.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;

@Service
public class GitHubAppService {

    private final JwtService jwtService;
    private static final Logger log = LoggerFactory.getLogger(GitHubAppService.class);
    private static final int TOKEN_REFRESH_BUFFER_SECONDS = 300; // refresh 5 min before expiry

    private final GitHubAppProperties props;
    private final RestClient restClient;
    private final UserService userService;
    private final ProjectService projectService;
    private final AuthorizationService authorizationService;
    private volatile RSAPrivateKey privateKey;

    private final ConcurrentHashMap<Long, CachedToken> tokenCache = new ConcurrentHashMap<>();

    public record InstallationContext(
            User user,
            Project project) {
    }

    private record CachedToken(String token, Instant expiresAt) {
        boolean isValid() {
            return Instant.now().isBefore(expiresAt.minusSeconds(TOKEN_REFRESH_BUFFER_SECONDS));
        }
    }

    public GitHubAppService(GitHubAppProperties props, JwtService jwtService, UserService userService, ProjectService projectService, AuthorizationService authorizationService) {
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
    }

    private RSAPrivateKey getPrivateKey() {
        if (privateKey == null) {
            synchronized (this) {
                if (privateKey == null) {
                    privateKey = parsePrivateKey(props.getPrivateKey());
                }
            }
        }
        return privateKey;
    }

    // ── GitHub App JWT ────────────────────────────────────────────────────────

    public String generateAppJwt() {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(props.getAppId())
                .issuedAt(Date.from(now.minusSeconds(60))) // 60s clock skew buffer
                .expiration(Date.from(now.plusSeconds(540))) // 9 min (max is 10)
                .signWith(getPrivateKey(), Jwts.SIG.RS256)
                .compact();
    }

    // ── Installation token ────────────────────────────────────────────────────

    public String getInstallationToken(Long installationId) {
        CachedToken cached = tokenCache.get(installationId);
        if (cached != null && cached.isValid()) {
            return cached.token();
        }
        return mintAndCacheToken(installationId);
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

        tokenCache.put(installationId, new CachedToken(token, expiresAt));
        log.debug("Minted new installation token for installation {}, expires at {}", installationId, expiresAt);
        return token;
    }

    public String generateInstallationTokenString(UUID userId, UUID projectId) {
        int expiryTimeInS = 15 * 60;
        Map<String, String> claims = Map.of(
                "tokenType", TokenType.GITHUB_INSTALLATION.name(),
                "projectId", projectId.toString()
        );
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

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Parses an RSA private key using only the JDK — no BouncyCastle required.
     *
     * Accepts three input formats:
     * 1. PKCS#8 PEM (-----BEGIN PRIVATE KEY-----)
     * 2. PKCS#1 PEM (-----BEGIN RSA PRIVATE KEY-----)
     * 3. Raw base64 with no headers (GitHub App .pem content without the wrapper
     * lines)
     *
     * PKCS#1 keys are wrapped into a PKCS#8 DER envelope before being fed to
     * KeyFactory,
     * which only understands PKCS#8.
     */
    private RSAPrivateKey parsePrivateKey(String raw) {
        try {
            String cleaned = raw.trim()
                    .replace("\\n", "\n")
                    .replaceAll("-----BEGIN[^-]*-----", "")
                    .replaceAll("-----END[^-]*-----", "")
                    .replaceAll("\\s", "");

            byte[] keyBytes = Base64.getDecoder().decode(cleaned);

            // If the PEM said "BEGIN PRIVATE KEY" it is already PKCS#8
            boolean isPkcs8 = raw.contains("BEGIN PRIVATE KEY");
            byte[] pkcs8Bytes = isPkcs8 ? keyBytes : wrapPkcs1InPkcs8(keyBytes);

            return (RSAPrivateKey) KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(pkcs8Bytes));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse GitHub App private key", e);
        }
    }

    /**
     * Wraps raw PKCS#1 RSA key bytes inside a PKCS#8 PrivateKeyInfo DER structure.
     * Equivalent to: openssl pkcs8 -topk8 -nocrypt
     */
    private byte[] wrapPkcs1InPkcs8(byte[] pkcs1) {
        // AlgorithmIdentifier SEQUENCE { OID rsaEncryption, NULL }
        byte[] algId = {
                0x30, 0x0d,
                0x06, 0x09, 0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 0x01, 0x01, 0x01,
                0x05, 0x00
        };
        byte[] version = { 0x02, 0x01, 0x00 };
        byte[] octetStr = derTlv(0x04, pkcs1);

        byte[] inner = concat(version, concat(algId, octetStr));
        return derTlv(0x30, inner);
    }

    private byte[] derTlv(int tag, byte[] value) {
        byte[] len = derLen(value.length);
        byte[] out = new byte[1 + len.length + value.length];
        out[0] = (byte) tag;
        System.arraycopy(len, 0, out, 1, len.length);
        System.arraycopy(value, 0, out, 1 + len.length, value.length);
        return out;
    }

    private byte[] derLen(int n) {
        if (n < 128)
            return new byte[] { (byte) n };
        if (n < 256)
            return new byte[] { (byte) 0x81, (byte) n };
        return new byte[] { (byte) 0x82, (byte) (n >> 8), (byte) (n & 0xff) };
    }

    private byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}
