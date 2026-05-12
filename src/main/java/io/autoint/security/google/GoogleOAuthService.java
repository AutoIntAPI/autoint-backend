package io.autoint.security.google;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import io.autoint.enums.UserRoleName;
import io.autoint.model.dto.TokenPair;
import io.autoint.model.entity.User;
import io.autoint.repository.UserRepository;
import io.autoint.security.jwt.JwtService;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class GoogleOAuthService {

    private static final String GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String GOOGLE_USERINFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo";

    private final GoogleOAuthProperties googleOAuthProperties;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;
    private final WebClient webClient;

    public GoogleOAuthService(GoogleOAuthProperties googleOAuthProperties,
                              UserRepository userRepository,
                              JwtService jwtService,
                              UserDetailsService userDetailsService,
                              WebClient.Builder webClientBuilder) {
        this.googleOAuthProperties = googleOAuthProperties;
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.webClient = webClientBuilder.build();
    }

    @Transactional
    public TokenPair handleCallback(String code) {
        Map<String, Object> tokenResponse = exchangeCodeForToken(code);
        String accessToken = (String) tokenResponse.get("access_token");

        Map<String, Object> userInfo = fetchUserInfo(accessToken);

        String googleId = (String) userInfo.get("sub");
        String email = ((String) userInfo.get("email")).trim().toLowerCase();
        String name = (String) userInfo.get("name");
        String picture = (String) userInfo.get("picture");

        User user = resolveUser(googleId, email, name, picture);

        var userDetails = userDetailsService.loadUserByUsername(user.getEmail());
        var authentication = new UsernamePasswordAuthenticationToken(
                userDetails, null, userDetails.getAuthorities());

        return jwtService.generateTokenPair(authentication);
    }

    private User resolveUser(String googleId, String email, String name, String picture) {
        Optional<User> byGoogleId = userRepository.findByGoogleId(googleId);
        if (byGoogleId.isPresent()) {
            User user = byGoogleId.get();
            user.setLastLoginAt(LocalDateTime.now());
            return userRepository.save(user);
        }

        Optional<User> byEmail = userRepository.findByEmail(email);
        if (byEmail.isPresent()) {
            User user = byEmail.get();
            user.setGoogleId(googleId);
            user.setEmailVerified(true);
            if (user.getAvatarUrl() == null && picture != null) {
                user.setAvatarUrl(picture);
            }
            user.setLastLoginAt(LocalDateTime.now());
            return userRepository.save(user);
        }

        User newUser = User.builder()
                .email(email)
                .googleId(googleId)
                .displayName(name)
                .avatarUrl(picture)
                .emailVerified(true)
                .roles(Set.of(UserRoleName.USER))
                .build();
        return userRepository.save(newUser);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> exchangeCodeForToken(String code) {
        try {
            return webClient.post()
                    .uri(GOOGLE_TOKEN_URL)
                    .body(BodyInserters.fromFormData("code", code)
                            .with("client_id", googleOAuthProperties.getClientId())
                            .with("client_secret", googleOAuthProperties.getClientSecret())
                            .with("redirect_uri", googleOAuthProperties.getRedirectUri())
                            .with("grant_type", "authorization_code"))
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();
        } catch (WebClientResponseException e) {
            log.error("Google token exchange failed: {}", e.getResponseBodyAsString());
            throw new IllegalArgumentException("Failed to exchange Google authorization code");
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> fetchUserInfo(String accessToken) {
        try {
            return webClient.get()
                    .uri(GOOGLE_USERINFO_URL)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();
        } catch (WebClientResponseException e) {
            log.error("Google userinfo fetch failed: {}", e.getResponseBodyAsString());
            throw new IllegalArgumentException("Failed to fetch user info from Google");
        }
    }
}
