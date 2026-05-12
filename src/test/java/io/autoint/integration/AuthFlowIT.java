package io.autoint.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import io.autoint.enums.UserStatus;
import io.autoint.integration.support.IntegrationTestBase;
import io.autoint.model.dto.TokenPair;
import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RefreshTokenRequest;
import io.autoint.model.dto.request.RegisterRequest;
import io.autoint.model.dto.request.SelfDeactivateRequest;

class AuthFlowIT extends IntegrationTestBase {

    @Test
    void register_validUser_persistsUser() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content(toJson(RegisterRequest.builder().email("alice@test.com").password("password").build())))
            .andExpect(status().isOk());
        var user = userRepository.findByEmail("alice@test.com").orElseThrow();
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.getRoles()).extracting(Enum::name).contains("USER");
    }

    @Test
    void register_duplicateUsername_returnsBadRequest() throws Exception {
        registerUser("alice", "password");
        var actions = mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content(toJson(RegisterRequest.builder().email("alice@test.com").password("other").build())));
        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/api/auth/register");
    }

    @Test
    void login_wrongPassword_returnsUnauthorized() throws Exception {
        registerUser("alice", "password");
        mockMvc.perform(post("/api/auth/login")
                .contentType(APPLICATION_JSON)
                .content(toJson(new LoginRequest("alice@test.com", "wrong"))))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void login_correctCredentials_returnsTokenPair() throws Exception {
        TokenPair tokenPair = registerAndLoginTokens("alice", "password");
        assertThat(tokenPair.getAccessToken()).isNotBlank();
        assertThat(tokenPair.getRefreshToken()).isNotBlank();
    }

    @Test
    void protectedEndpoint_withValidToken_returns200() throws Exception {
        String token = registerAndLogin("alice", "password");
        mockMvc.perform(get("/users/me").with(bearerToken(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").exists())
            .andExpect(jsonPath("$.email").value("alice@test.com"));
    }

    @Test
    void refreshToken_returnsNewAccessTokenPair() throws Exception {
        TokenPair initialTokens = registerAndLoginTokens("alice", "password");
        var result = mockMvc.perform(post("/api/auth/refresh-token")
                .contentType(APPLICATION_JSON)
                .content(toJson(new RefreshTokenRequest(initialTokens.getRefreshToken()))))
            .andExpect(status().isOk()).andReturn();
        TokenPair refreshed = objectMapper.readValue(result.getResponse().getContentAsString(), TokenPair.class);
        assertThat(refreshed.getAccessToken()).isNotBlank();
        assertThat(refreshed.getRefreshToken()).isEqualTo(initialTokens.getRefreshToken());
    }

    @Test
    void selfDeactivate_marksUserInactive_andBlocksLogin() throws Exception {
        TokenPair tokenPair = registerAndLoginTokens("alice", "password");
        mockMvc.perform(post("/users/me/deactivate")
                .with(bearerToken(tokenPair.getAccessToken()))
                .contentType(APPLICATION_JSON)
                .content(toJson(SelfDeactivateRequest.builder().confirmPassword("password").build())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Your account has been deactivated."));
        assertThat(userRepository.findByEmail("alice@test.com").orElseThrow().getStatus()).isEqualTo(UserStatus.INACTIVE);
        mockMvc.perform(post("/api/auth/login")
                .contentType(APPLICATION_JSON)
                .content(toJson(new LoginRequest("alice@test.com", "password"))))
            .andExpect(status().isUnauthorized());
    }

    // ── Negative path tests ───────────────────────────────────────────────────

    @Test
    void register_blankUsername_returnsBadRequest() throws Exception {
        var actions = mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content(toJson(RegisterRequest.builder().email("").password("password").build())));
        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/api/auth/register");
    }

    @Test
    void register_blankPassword_returnsBadRequest() throws Exception {
        var actions = mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content(toJson(RegisterRequest.builder().email("alice@test.com").password("").build())));
        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/api/auth/register");
    }

    @Test
    void login_unknownUser_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                .contentType(APPLICATION_JSON)
                .content(toJson(new LoginRequest("nobody@test.com", "password"))))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void login_inactiveUser_returnsUnauthorized() throws Exception {
        TokenPair tokens = registerAndLoginTokens("alice", "password");
        mockMvc.perform(post("/users/me/deactivate")
                .with(bearerToken(tokens.getAccessToken()))
                .contentType(APPLICATION_JSON)
                .content(toJson(SelfDeactivateRequest.builder().confirmPassword("password").build())))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/login")
                .contentType(APPLICATION_JSON)
                .content(toJson(new LoginRequest("alice@test.com", "password"))))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshToken_invalidToken_returnsBadRequest() throws Exception {
        registerAndLoginTokens("alice", "password");
        mockMvc.perform(post("/api/auth/refresh-token")
                .contentType(APPLICATION_JSON)
                .content(toJson(new RefreshTokenRequest("this-is-not-a-valid-token"))))
            .andExpect(status().isBadRequest());
    }

    @Test
    void refreshToken_missingBody_returnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/auth/refresh-token")
                .contentType(APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void protectedEndpoint_noToken_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/users/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpoint_malformedToken_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/users/me").header("Authorization", "Bearer not.a.jwt"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void selfDeactivate_wrongConfirmPassword_returnsBadRequest() throws Exception {
        TokenPair tokens = registerAndLoginTokens("alice", "password");
        var actions = mockMvc.perform(post("/users/me/deactivate")
                .with(bearerToken(tokens.getAccessToken()))
                .contentType(APPLICATION_JSON)
                .content(toJson(SelfDeactivateRequest.builder().confirmPassword("wrong").build())));
        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/users/me/deactivate");
    }

    @Test
    void selfDeactivate_unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/users/me/deactivate")
                .contentType(APPLICATION_JSON)
                .content(toJson(SelfDeactivateRequest.builder().confirmPassword("password").build())))
            .andExpect(status().isUnauthorized());
    }
}
