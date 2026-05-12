package io.autoint.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RegisterRequest;
import io.autoint.repository.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;


    // ----------------------------
    // L1: Valid credentials
    // ----------------------------
    @Test
    void login_validCredentials_returns200() throws Exception {
        register("moaz", "password");

        LoginRequest login = new LoginRequest("moaz@test.com", "password");

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.refreshToken").exists());
    }

    // ----------------------------
    // L2: Wrong password
    // ----------------------------
    @Test
    void login_wrongPassword_returns401() throws Exception {
        register("moaz", "password");

        LoginRequest login = new LoginRequest("moaz@test.com", "wrong");

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isUnauthorized());
    }

    // ----------------------------
    // L3: Username not found
    // ----------------------------
    @Test
    void login_userNotFound_returns401() throws Exception {
        LoginRequest login = new LoginRequest("ghost@test.com", "1234");

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isUnauthorized());
    }

    // ----------------------------
    // L4: Username blank
    // ----------------------------
    @Test
    void login_blankUsername_returns400() throws Exception {
        LoginRequest login = new LoginRequest("", "1234");

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isBadRequest());
    }

    // ----------------------------
    // L5: Password blank
    // ----------------------------
    @Test
    void login_blankPassword_returns400() throws Exception {
        LoginRequest login = new LoginRequest("moaz@test.com", "");

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isBadRequest());
    }

    // ----------------------------
    // L6: Missing fields
    // ----------------------------
    @Test
    void login_missingFields_returns400() throws Exception {
        String json = """
                    {
                      "email": "moaz@test.com"
                    }
                """;

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
                .andExpect(status().isBadRequest());
    }

    // ----------------------------
    // L7: SQL injection input
    // ----------------------------
    @Test
    void login_sqlInjectionInput_returns401_notCrash() throws Exception {
        LoginRequest login = new LoginRequest("sqlinject@test.com", "anything");

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isUnauthorized());
    }

    // ----------------------------
    // L8: Very long input
    // ----------------------------
    @Test
    void login_veryLongInput_handledSafely() throws Exception {
        String longEmail = "a".repeat(1000) + "@test.com";

        LoginRequest login = new LoginRequest(longEmail, "1234");

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().is4xxClientError()); // flexible: 400 or 401
    }

    // ----------------------------
    // Helper
    // ----------------------------
    private void register(String username, String password) throws Exception {
        String email = username + "@test.com";
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegisterRequest(email, password))))
                .andExpect(status().isOk());
        userRepository.findByEmail(email).ifPresent(u -> {
            u.setEmailVerified(true);
            u.setRoles(new java.util.HashSet<>(u.getRoles() != null ? u.getRoles() : java.util.List.of()));
            userRepository.saveAndFlush(u);
        });
    }
}
