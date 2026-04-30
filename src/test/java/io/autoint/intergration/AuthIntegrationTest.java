package io.autoint.intergration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RegisterRequest;
import io.autoint.repository.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private ObjectMapper objectMapper;

        @Autowired
        private UserRepository userRepository;

        @BeforeEach
        void cleanDatabase() {
                userRepository.deleteAll();
        }

        @Test
        void shouldRegisterUserInDatabase() throws Exception {

                RegisterRequest request = new RegisterRequest();
                request.setUsername("moaz");
                request.setPassword("123456");

                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isOk());

                // 🔥 REAL DB CHECK
                assert (userRepository.existsByUsername("moaz"));
        }

        @Test
        void shouldLoginAndReturnTokens() throws Exception {

                // first register user
                RegisterRequest register = new RegisterRequest();
                register.setUsername("moaz");
                register.setPassword("123456");

                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(register)));

                // login
                LoginRequest login = new LoginRequest();
                login.setUsername("moaz");
                login.setPassword("123456");

                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(login)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.accessToken").exists())
                                .andExpect(jsonPath("$.refreshToken").exists());
        }

        @Test
        void shouldRejectUnauthenticatedRequest() throws Exception {

                mockMvc.perform(post("/api/users/me"))
                                .andExpect(status().isForbidden()); // or 401 depending config
        }

        @Test
        void shouldRefreshTokenSuccessfully() throws Exception {

                // 1. REGISTER USER
                RegisterRequest register = new RegisterRequest();
                register.setUsername("moaz");
                register.setPassword("123456");

                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(register)))
                                .andExpect(status().isOk());

                // 2. LOGIN USER → GET TOKENS
                LoginRequest login = new LoginRequest();
                login.setUsername("moaz");
                login.setPassword("123456");

                String loginResponse = mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(login)))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                // extract refresh token
                String refreshToken = objectMapper
                                .readTree(loginResponse)
                                .get("refreshToken")
                                .asText();

                // 3. CALL REFRESH TOKEN API
                mockMvc.perform(post("/api/auth/refresh-token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                    "refreshToken": "%s"
                                                }
                                                """.formatted(refreshToken)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.accessToken").exists());
        }

        // --- 1. REGISTER PARTITIONS (Username/Password Constraints) ---

        @Test
        @DisplayName("ISP: Valid Boundary - Username length 3 (Min)")
        void registerMinBoundary() throws Exception {
                RegisterRequest request = new RegisterRequest("abc", "123456");
                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isOk());
        }

        @Test
        @DisplayName("ISP: Valid Boundary - Username length 10 (Max)")
        void registerMaxBoundary() throws Exception {
                RegisterRequest request = new RegisterRequest("user123456", "123456");
                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isOk());
        }

        @Test
        @DisplayName("ISP: Invalid Partition - Username too short (<3)")
        void registerInvalidShortUsername() throws Exception {
                RegisterRequest request = new RegisterRequest("mo", "123456");
                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("ISP: Invalid Partition - Password too short (<3)")
        void registerInvalidShortPassword() throws Exception {
                RegisterRequest request = new RegisterRequest("moaz", "12");
                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isBadRequest());
        }

        // --- 2. LOGIN & PROFILE PARTITIONS ---

        @Test
        @DisplayName("ISP: Valid - Full Auth Cycle and Profile Fetch")
        void shouldCompleteAuthCycle() throws Exception {
                // Register
                RegisterRequest reg = new RegisterRequest("tester", "password");
                mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(reg)));

                // Login
                LoginRequest login = new LoginRequest("tester", "password");
                String response = mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(login)))
                                .andExpect(status().isOk())
                                .andReturn().getResponse().getContentAsString();

                String token = objectMapper.readTree(response).get("accessToken").asText();

                // Get Me (Valid Partition)
                mockMvc.perform(get("/users/me")
                                .header("Authorization", "Bearer " + token))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.id").exists())
                                .andExpect(jsonPath("$.emailVerified").exists());
        }

        @Test
        @DisplayName("ISP: Invalid Partition - Login with incorrect credentials")
        void loginInvalidCredentials() throws Exception {
                LoginRequest login = new LoginRequest("nonexistent", "wrongpass");
                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(login)))
                                .andExpect(status().isUnauthorized());
        }

        // --- 3. REFRESH TOKEN PARTITIONS ---

        @Test
        @DisplayName("ISP: Invalid Partition - Malformed Refresh Token")
        void refreshTokenInvalidFormat() throws Exception {
                mockMvc.perform(post("/api/auth/refresh-token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"refreshToken\": \"not-a-real-jwt-token\"}"))
                                .andExpect(status().is(400));
        }

        @Test
        @DisplayName("ISP: Invalid Partition - Missing Refresh Token")
        void refreshTokenMissing() throws Exception {
                mockMvc.perform(post("/api/auth/refresh-token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                                .andExpect(status().isBadRequest());
        }

        // --- 4. AUTHORIZATION PARTITIONS ---

        @Test
        @DisplayName("ISP: Invalid Partition - Access Protected Resource Without Token")
        void getMeUnauthorized() throws Exception {
                mockMvc.perform(get("/api/users/me"))
                                .andExpect(status().isForbidden()); // Security block
        }
}