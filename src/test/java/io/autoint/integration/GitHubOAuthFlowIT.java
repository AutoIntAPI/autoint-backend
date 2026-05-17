package io.autoint.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.autoint.integration.support.IntegrationTestBase;
import io.autoint.model.entity.User;
import io.autoint.security.oauth.GitHubOAuthClient;
import io.autoint.security.oauth.OAuthIdentity;
import io.autoint.security.oauth.OAuthStateService;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

class GitHubOAuthFlowIT extends IntegrationTestBase {

    @Autowired
    private OAuthStateService oAuthStateService;

    @Autowired
    private StubGitHubOAuthClient stubGitHubOAuthClient;

    @Test
    void callback_googleFirstUser_autoLinksAndLogsIn() throws Exception {
        registerUser("alice", "password");
        User existing = userRepository.findByEmail("alice@test.com").orElseThrow();
        existing.setGoogleId("google-1");
        userRepository.saveAndFlush(existing);

        stubGitHubOAuthClient.setIdentity("code-1",
                new OAuthIdentity("github", "gh-123", "alice@test.com", true, "Alice", null));

        String state = oAuthStateService.createStateToken();

        mockMvc.perform(get("/api/auth/github/callback")
                        .param("code", "code-1")
                        .param("state", state))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.tokenPair.accessToken").exists())
                .andExpect(jsonPath("$.tokenPair.refreshToken").exists());

        User updated = userRepository.findByEmail("alice@test.com").orElseThrow();
        assertThat(updated.getGithubId()).isEqualTo("gh-123");
        assertThat(updated.getGoogleId()).isEqualTo("google-1");
    }

    @Test
    void callback_missingEmail_returnsEmailRequired_thenCompleteEmail_logsIn() throws Exception {
        stubGitHubOAuthClient.setIdentity("code-2",
                new OAuthIdentity("github", "gh-999", null, false, "Bob", null));

        String state = oAuthStateService.createStateToken();
        String pendingToken = mockMvc.perform(get("/api/auth/github/callback")
                        .param("code", "code-2")
                        .param("state", state))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EMAIL_REQUIRED"))
                .andReturn().getResponse().getContentAsString();

        String extractedPending = objectMapper.readTree(pendingToken).get("pendingOAuthToken").asText();

        mockMvc.perform(post("/api/auth/github/complete-email")
                        .contentType(APPLICATION_JSON)
                        .content("{\"pendingOAuthToken\":\"" + extractedPending + "\",\"email\":\"bob@test.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.tokenPair.accessToken").exists());

        User created = userRepository.findByEmail("bob@test.com").orElseThrow();
        assertThat(created.getGithubId()).isEqualTo("gh-999");
    }

    @TestConfiguration
    static class OAuthStubConfig {
        @Bean
        @Primary
        StubGitHubOAuthClient gitHubOAuthClient() {
            return new StubGitHubOAuthClient();
        }
    }

    static class StubGitHubOAuthClient implements GitHubOAuthClient {
        private final Map<String, OAuthIdentity> identities = new java.util.concurrent.ConcurrentHashMap<>();

        void setIdentity(String code, OAuthIdentity identity) {
            identities.put(code, identity);
        }

        @Override
        public OAuthIdentity fetchIdentityFromCode(String code) {
            OAuthIdentity identity = identities.get(code);
            if (identity == null) {
                throw new IllegalArgumentException("No identity stubbed for code: " + code);
            }
            return identity;
        }
    }
}
