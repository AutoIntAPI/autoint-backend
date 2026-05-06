package io.autoint.integration.support;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.HashSet;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.autoint.controller.support.ControllerTestBase;
import io.autoint.model.dto.TokenPair;
import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RegisterRequest;
import io.autoint.model.entity.User;
import io.autoint.service.AttachmentService;
import io.autoint.service.EmailService;
import io.autoint.service.GitHubApiClient;

public abstract class IntegrationTestBase extends ControllerTestBase {

    @MockBean
    protected EmailService emailService;

    @Autowired
    protected AttachmentService attachmentService;

    @Autowired
    protected ObjectMapper objectMapper;

    @BeforeEach
    void stubGitHubRepoLookup() {
        given(gitHubApiClient.fetchRepo(anyString(), anyString())).willAnswer(invocation -> {
            String fullName = invocation.getArgument(0);
            String repoName = fullName.contains("/") ? fullName.substring(fullName.lastIndexOf('/') + 1) : fullName;
            return new GitHubApiClient.RepoInfo(repoName, fullName, "main", "https://github.com/" + fullName);
        });
    }

    protected void registerUser(String username, String password) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegisterRequest(username, password))))
                .andReturn();
    }

    protected TokenPair loginAndGetTokens(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest(username, password))))
                .andReturn();

        return objectMapper.readValue(result.getResponse().getContentAsString(), TokenPair.class);
    }

    protected TokenPair registerAndLoginTokens(String username, String password) throws Exception {
        registerUser(username, password);

        User user = userRepository.findByUsername(username).orElseThrow();
        user.setEmail(username + "@test.com");
        if (user.getRoles() != null) {
            user.setRoles(new HashSet<>(user.getRoles()));
        }
        userRepository.saveAndFlush(user);

        return loginAndGetTokens(username, password);
    }

    protected RequestPostProcessor bearerToken(String token) {
        return request -> {
            request.addHeader("Authorization", "Bearer " + token);
            return request;
        };
    }

    protected HttpHeaders authHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }

    protected GitHubApiClient.RepoInfo stubGitHubRepo(String fullName, String defaultBranch) {
        String repoName = fullName.contains("/") ? fullName.substring(fullName.lastIndexOf('/') + 1) : fullName;
        GitHubApiClient.RepoInfo repoInfo = new GitHubApiClient.RepoInfo(
                repoName,
                fullName,
                defaultBranch,
                "https://github.com/" + fullName);

        given(gitHubApiClient.fetchRepo(fullName, "test-token")).willReturn(repoInfo);
        return repoInfo;
    }
}