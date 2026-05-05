package io.autoint.controller;

import static io.autoint.controller.support.RequestFactory.validLoginRequest;
import static io.autoint.controller.support.RequestFactory.validRefreshTokenRequest;
import static io.autoint.controller.support.RequestFactory.validRegisterRequest;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.model.dto.TokenPair;
import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RegisterRequest;

class AuthControllerTest extends ControllerTestBase {

    @Test
    void registerUser_validRequest_returns200() throws Exception {
        RegisterRequest request = validRegisterRequest();
        willDoNothing().given(authService).registerUser(any(RegisterRequest.class));

        mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
            .andExpect(content().string("User registered successfully"));
    }

    @ParameterizedTest
    @MethodSource("invalidRegisterRequests")
    void registerUser_invalidInput_returns400(RegisterRequest request, String expectedMessage) throws Exception {
        var actions = mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/api/auth/register")
            .andExpect(jsonPath("$.message", containsString(expectedMessage)));
    }

    @Test
    void login_validRequest_returnsTokenPair() throws Exception {
        LoginRequest request = validLoginRequest();
        given(authService.login(any(LoginRequest.class)))
            .willReturn(new TokenPair("access-token", "refresh-token"));

        mockMvc.perform(post("/api/auth/login")
                .contentType(APPLICATION_JSON)
                .content(toJson(request)))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
            .andExpect(jsonPath("$.accessToken").value("access-token"))
            .andExpect(jsonPath("$.refreshToken").value("refresh-token"));
    }

    @ParameterizedTest
    @MethodSource("invalidLoginRequests")
    void login_invalidInput_returns400(LoginRequest request, String expectedMessage) throws Exception {
        var actions = mockMvc.perform(post("/api/auth/login")
                .contentType(APPLICATION_JSON)
                .content(toJson(request)));

        assertErrorEnvelope(actions, HttpStatus.BAD_REQUEST, "/api/auth/login")
            .andExpect(jsonPath("$.message", containsString(expectedMessage)));
    }

    @Test
    void refreshToken_validRequest_returnsTokenPair() throws Exception {
        given(authService.refreshToken(any()))
            .willReturn(new TokenPair("access-token", "refresh-token"));

        mockMvc.perform(post("/api/auth/refresh-token")
                .contentType(APPLICATION_JSON)
                .content(toJson(validRefreshTokenRequest())))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
            .andExpect(jsonPath("$.accessToken").value("access-token"))
            .andExpect(jsonPath("$.refreshToken").value("refresh-token"));
    }

    private static Stream<Arguments> invalidRegisterRequests() {
        return Stream.of(
            Arguments.of(new RegisterRequest(null, "password"), "Username is required"),
            Arguments.of(new RegisterRequest("ab", "password"), "Username must be between 3 and 10 characters"),
            Arguments.of(new RegisterRequest("tester", null), "Password is required"),
            Arguments.of(new RegisterRequest("tester", "pw"), "Password must be at least 3 characters")
        );
    }

    private static Stream<Arguments> invalidLoginRequests() {
        return Stream.of(
            Arguments.of(new LoginRequest(null, "password"), "Username is required"),
            Arguments.of(new LoginRequest("tester", null), "Password is required")
        );
    }
}
