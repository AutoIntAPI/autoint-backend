package io.autoint.security.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import io.autoint.dto.auth.TokenPair;
import io.autoint.security.jwt.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Service
public class RefreshTokenCookieService {

    public static final String REFRESH_COOKIE_NAME = "autoint_refresh_token";

    private final JwtService jwtService;

    @Value("${autoint.jwt.refresh-cookie.path:/api/auth}")
    private String cookiePath;

    @Value("${autoint.jwt.refresh-cookie.same-site:Strict}")
    private String sameSite;

    @Value("${autoint.jwt.refresh-cookie.secure:true}")
    private boolean secure;

    public RefreshTokenCookieService(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    public void writeRefreshTokenCookie(HttpServletResponse response, TokenPair tokenPair) {
        if (tokenPair == null || tokenPair.getRefreshToken() == null || tokenPair.getRefreshToken().isBlank()) {
            return;
        }
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, tokenPair.getRefreshToken())
                .httpOnly(true)
                .secure(secure)
                .path(cookiePath)
                .sameSite(sameSite)
                .maxAge(jwtService.getRefreshExpirationSeconds())
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public void clearRefreshTokenCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(secure)
                .path(cookiePath)
                .sameSite(sameSite)
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public String extractRefreshToken(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return null;
        }
        for (var cookie : request.getCookies()) {
            if (REFRESH_COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
