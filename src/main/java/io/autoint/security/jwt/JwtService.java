package io.autoint.security.jwt;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import io.autoint.enums.TokenType;
import io.autoint.model.dto.TokenPair;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class JwtService {

    @Value("${autoint.jwt.secret}")
    private String jwtSecret;

    @Value("${autoint.jwt.expiration}")
    private long jwtExpirationS;

    @Value("${autoint.jwt.refresh-expiration}")
    private long refreshExpirationS;

    @Value("${autoint.invitation.token-expiration-days:7}")
    private long invitationExpirationDays;

    @Value("${autoint.email-verification.token-expiration-hours:24}")
    private long emailVerificationExpirationHours;

    public TokenPair generateTokenPair(Authentication authentication) {
        String accessToken = generateAccessToken(authentication);
        String refreshToken = generateRefreshToken(authentication);

        return new TokenPair(accessToken, refreshToken);
    }

    // Generate the access token
    public String generateAccessToken(Authentication authentication) {
        Map<String, String> claims = new HashMap<>();
        claims.put("tokenType", TokenType.ACCESS.name());
        return generateToken(authentication, jwtExpirationS, claims);
    }

    // Generate refresh token
    public String generateRefreshToken(Authentication authentication) {
        Map<String, String> claims = new HashMap<>();
        claims.put("tokenType", TokenType.REFRESH.name());
        return generateToken(authentication, refreshExpirationS, claims);
    }

    public String generateToken(Authentication authentication, long expirationInS, Map<String, String> claims) {
        UserDetails userPrincipal = (UserDetails) authentication.getPrincipal();
        return generateToken(userPrincipal.getUsername(), expirationInS, claims);
    }
    
    public String generateToken(
            String subject,
            long expirationInS,
            Map<String, ?> claims) {

        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expirationInS * 1000);

        return Jwts.builder()
                .header()
                .add("typ", "JWT")
                .and()
                .subject(subject)
                .claims(claims)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(getSignInKey())
                .compact();
    }

    public String generateInvitationToken(UUID invitationId, String email) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + invitationExpirationDays * 24 * 60 * 60 * 1000L);

        Map<String, String> claims = new HashMap<>();
        claims.put("tokenType", TokenType.INVITATION.name());
        claims.put("invitationId", invitationId.toString());

        return Jwts.builder()
                .header().add("typ", "JWT").and()
                .subject(email)
                .claims(claims)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(getSignInKey())
                .compact();
    }

    public String generateEmailVerificationToken(UUID userId, String email) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + emailVerificationExpirationHours * 60 * 60 * 1000L);

        Map<String, String> claims = new HashMap<>();
        claims.put("tokenType", TokenType.EMAIL_VERIFICATION.name());
        claims.put("userId", userId.toString());

        return Jwts.builder()
                .header().add("typ", "JWT").and()
                .subject(email)
                .claims(claims)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(getSignInKey())
                .compact();
    }

    public boolean isEmailVerificationToken(String token) {
        Claims claims = extractAllClaims(token);
        return claims != null && TokenType.EMAIL_VERIFICATION.name().equals(claims.get("tokenType"));
    }

    public UUID extractUserIdFromEmailVerificationToken(String token) {
        Claims claims = extractAllClaims(token);
        if (claims == null || !TokenType.EMAIL_VERIFICATION.name().equals(claims.get("tokenType"))) {
            return null;
        }
        String id = (String) claims.get("userId");
        return id != null ? UUID.fromString(id) : null;
    }

    public UUID extractInvitationId(String token) {
        Claims claims = extractAllClaims(token);
        if (claims == null || !TokenType.INVITATION.name().equals(claims.get("tokenType"))) {
            return null;
        }
        String id = (String) claims.get("invitationId");
        return id != null ? UUID.fromString(id) : null;
    }

    public boolean isInvitationToken(String token) {
        Claims claims = extractAllClaims(token);
        return claims != null && TokenType.INVITATION.name().equals(claims.get("tokenType"));
    }

    // Validate token
    public boolean validateTokenForUser(String token, UserDetails userDetails) {
        final String username = extractUsernameFromToken(token);
        return username != null
                && username.equals(userDetails.getUsername());
    }

    public boolean isValidToken(String token) {
        return extractAllClaims(token) != null;
    }

    public String extractUsernameFromToken(String token) {
        Claims claims = extractAllClaims(token);

        if (claims != null) {
            return claims.getSubject();
        }
        return null;
    }

    // Validate if the token is refresh token
    public boolean isRefreshToken(String token) {
        Claims claims = extractAllClaims(token);
        if (claims == null) {
            return false;
        }
        return TokenType.REFRESH.name().equals(claims.get("tokenType"));
    }

    public boolean isAccessToken(String token) {
        Claims claims = extractAllClaims(token);
        if (claims == null) {
            return false;
        }
        return TokenType.ACCESS.name().equals(claims.get("tokenType"));
    }

    public Claims extractAllClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(getSignInKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Invalid JWT token: {}", e.getMessage());
            return null;
        }
    }

    private SecretKey getSignInKey() {
        byte[] keyBytes = Decoders.BASE64.decode(jwtSecret);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public long getRefreshExpirationSeconds() {
        return refreshExpirationS;
    }
}
