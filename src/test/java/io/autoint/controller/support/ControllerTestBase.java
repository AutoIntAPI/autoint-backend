package io.autoint.controller.support;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doNothing;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.BreakingChangeType;
import io.autoint.enums.PRStatus;
import io.autoint.enums.RepoProvider;
import io.autoint.enums.RepoStatus;
import io.autoint.enums.Severity;
import io.autoint.enums.UserRoleName;
import io.autoint.enums.WebhookStatus;
import io.autoint.model.dto.request.CreateOrganizationRequest;
import io.autoint.model.dto.request.CreateProjectRequest;
import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RegisterRequest;
import io.autoint.model.entity.BreakingChange;
import io.autoint.model.entity.Project;
import io.autoint.model.entity.PullRequest;
import io.autoint.model.entity.Repo;
import io.autoint.model.entity.User;
import io.autoint.repository.AttachmentRepository;
import io.autoint.repository.BreakingChangeRepository;
import io.autoint.repository.InvitationRepository;
import io.autoint.repository.OrganizationMemberRepository;
import io.autoint.repository.OrganizationRepository;
import io.autoint.repository.PRCommentRepository;
import io.autoint.repository.ProjectMemberRepository;
import io.autoint.repository.ProjectRepository;
import io.autoint.repository.PullRequestRepository;
import io.autoint.repository.RepoRepository;
import io.autoint.repository.UserRepository;
import io.autoint.service.GitHubApiClient;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
public abstract class ControllerTestBase {

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected OrganizationRepository organizationRepository;

    @Autowired
    protected OrganizationMemberRepository organizationMemberRepository;

    @Autowired
    protected ProjectRepository projectRepository;

    @Autowired
    protected ProjectMemberRepository projectMemberRepository;

    @Autowired
    protected RepoRepository repoRepository;

    @Autowired
    protected PullRequestRepository pullRequestRepository;

    @Autowired
    protected BreakingChangeRepository breakingChangeRepository;

    @Autowired
    protected PRCommentRepository prCommentRepository;

    @Autowired
    protected InvitationRepository invitationRepository;

    @Autowired
    protected AttachmentRepository attachmentRepository;

    @MockBean
    protected GitHubApiClient gitHubApiClient;

    @BeforeEach
    void stubExternalClients() {
        given(gitHubApiClient.listOpenPullRequests(anyString(), anyString())).willReturn(List.of());
        doNothing().when(gitHubApiClient)
                .installWebhook(anyString(), anyString(), anyString(), anyString());
    }

    protected String toJson(Object value) throws JsonProcessingException {
        return objectMapper.writeValueAsString(value);
    }

    protected String registerAndLogin(String username, String password) throws Exception {
        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
        .contentType(APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(new RegisterRequest(username, password))))
        .andReturn();

if (regResult.getResponse().getStatus() != 200) {
    throw new IllegalStateException("Registration failed for '" + username 
        + "': " + regResult.getResponse().getContentAsString());
}

        // Fetch the managed entity and set email
        // Use saveAndFlush to ensure the update is visible to subsequent requests
        User user = userRepository.findByUsername(username).orElseThrow();
        user.setEmail(username + "@test.com");
        // Defensive mutable copy — avoids UnsupportedOperationException from
        // Hibernate trying to clear() an immutable Set.of(...) during merge
        if (user.getRoles() != null) {
            user.setRoles(new HashSet<>(user.getRoles()));
        }
        userRepository.saveAndFlush(user);

        String response = mockMvc.perform(post("/api/auth/login")
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest(username, password))))
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(response).get("accessToken").asText();
    }

    protected String registerAndLoginAsAdmin(String username, String password) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegisterRequest(username, password))))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());

        User user = userRepository.findByUsername(username).orElseThrow();
        user.setEmail(username + "@test.com");
        // Always start from a mutable copy of existing roles before adding ADMIN
        HashSet<UserRoleName> roles = new HashSet<>(
                user.getRoles() != null ? user.getRoles() : List.of());
        roles.add(UserRoleName.USER);
        roles.add(UserRoleName.ADMIN);
        user.setRoles(roles);
        userRepository.saveAndFlush(user);

        String response = mockMvc.perform(post("/api/auth/login")
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest(username, password))))
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(response).get("accessToken").asText();
    }

    protected UUID createOrganization(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/organizations")
                .header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        CreateOrganizationRequest.builder().name(name).build())))
                .andReturn();
        return UUID.fromString(objectMapper.readTree(
                result.getResponse().getContentAsString()).get("id").asText());
    }

    protected UUID createProject(String token, UUID orgId, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                .header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        CreateProjectRequest.builder().name(name).isPublic(false).build())))
                .andReturn();
        return UUID.fromString(objectMapper.readTree(
                result.getResponse().getContentAsString()).get("id").asText());
    }

    protected Repo createRepo(Project project, UUID connectedBy, String fullName, RepoProvider provider) {
        return repoRepository.save(Repo.builder()
                .project(project)
                .provider(provider)
                .name(fullName.contains("/") ? fullName.split("/")[1] : fullName)
                .fullName(fullName)
                .repositoryUrl("https://github.com/" + fullName)
                .accessToken("test-token")
                .webhookSecret(UUID.randomUUID().toString())
                .webhookUrl("http://localhost:8080/webhooks/github")
                .webhookStatus(WebhookStatus.ACTIVE)
                .status(RepoStatus.CONNECTED)
                .defaultBranch("main")
                .connectedBy(connectedBy)
                .build());
    }

    protected PullRequest seedPullRequest(UUID repoId, int prNumber, String title, PRStatus status) {
        return seedPullRequest(repoId, prNumber, title, status, AnalysisStatus.PENDING, "testuser");
    }

    protected PullRequest seedPullRequest(UUID repoId, int prNumber, String title,
            PRStatus status, AnalysisStatus analysisStatus, String author) {
        Repo repo = repoRepository.findById(repoId).orElseThrow();
        return pullRequestRepository.save(PullRequest.builder()
                .repo(repo)
                .prNumber(prNumber)
                .title(title)
                .author(author)
                .sourceBranch("feature-branch")
                .targetBranch("main")
                .status(status)
                .analysisStatus(analysisStatus)
                .build());
    }

    protected BreakingChange seedBreakingChange(PullRequest pr, Severity severity) {
        return breakingChangeRepository.save(BreakingChange.builder()
                .pullRequest(pr)
                .type(BreakingChangeType.MAJOR)
                .severity(severity)
                .apiEndpoint("/api/v1/resource")
                .description("Removed required field")
                .recommendation("Add backward-compatible default")
                .build());
    }

    protected ResultActions assertErrorEnvelope(ResultActions actions,
            org.springframework.http.HttpStatus status,
            String path) throws Exception {
        return actions
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .status().is(status.value()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.status").value(status.value()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.error").value(status.getReasonPhrase()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.message").exists())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.path").value(path))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.timestamp").exists());
    }

    protected String responseBody(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }
}