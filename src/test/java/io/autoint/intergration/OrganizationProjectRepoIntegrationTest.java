package io.autoint.intergration;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.autoint.enums.OrganizationMemberRole;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.RepoProvider;
import io.autoint.model.dto.request.AddOrUpdateOrganizationMemberRequest;
import io.autoint.model.dto.request.AddProjectMemberRequest;
import io.autoint.model.dto.request.ConnectRepoRequest;
import io.autoint.model.dto.request.CreateOrganizationRequest;
import io.autoint.model.dto.request.CreateProjectRequest;
import io.autoint.model.dto.request.DeleteOrganizationRequest;
import io.autoint.model.dto.request.DeleteProjectRequest;
import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RegisterRequest;
import io.autoint.model.dto.request.UpdateOrganizationRequest;
import io.autoint.model.dto.request.UpdateProjectMemberRoleRequest;
import io.autoint.model.dto.request.UpdateProjectRequest;
import io.autoint.model.dto.request.UpdateRepoRequest;
import io.autoint.model.entity.User;
import io.autoint.repository.OrganizationMemberRepository;
import io.autoint.repository.OrganizationRepository;
import io.autoint.repository.ProjectMemberRepository;
import io.autoint.repository.ProjectRepoRepository;
import io.autoint.repository.ProjectRepository;
import io.autoint.repository.RepoRepository;
import io.autoint.repository.UserRepository;
import io.autoint.service.GitHubApiClient;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrganizationProjectRepoIntegrationTest {

    private static final String TEST_ACCESS_TOKEN = "test-token";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationMemberRepository organizationMemberRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectMemberRepository projectMemberRepository;

    @Autowired
    private RepoRepository repoRepository;

    @Autowired
    private ProjectRepoRepository projectRepoRepository;

    @MockBean
    private GitHubApiClient gitHubApiClient;

    @BeforeEach
    void setUp() {
        // ── Stub GitHub API so tests never hit the real network ───────────────
        when(gitHubApiClient.fetchRepo(anyString(), anyString()))
                .thenAnswer(invocation -> {
                    String fullName = invocation.getArgument(0);
                    String repoName = fullName.contains("/")
                            ? fullName.substring(fullName.lastIndexOf('/') + 1)
                            : fullName;
                    return new GitHubApiClient.RepoInfo(repoName, fullName, "main",
                            "https://github.com/" + fullName);
                });
        when(gitHubApiClient.listOpenPullRequests(anyString(), anyString())).thenReturn(List.of());
        doNothing().when(gitHubApiClient).installWebhook(anyString(), anyString(), anyString(), anyString());

        // ── Clean the database ────────────────────────────────────────────────
        projectRepoRepository.deleteAll();
        projectMemberRepository.deleteAll();
        repoRepository.deleteAll();
        projectRepository.deleteAll();
        organizationMemberRepository.deleteAll();
        organizationRepository.deleteAll();
        userRepository.deleteAll();
    }

    // ═════════════════════════════════════════════════════════════════════
    // ORGANIZATION CRUD
    // ═════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("ORG-01: Create organization returns 201 and correct response fields")
    void shouldCreateOrganizationAndVerifyFields() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateOrganizationRequest.builder()
                                        .name("Acme Org")
                                        .description("Primary org")
                                        .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.name").value("Acme Org"))
                .andExpect(jsonPath("$.description").value("Primary org"))
                .andExpect(jsonPath("$.createdBy").exists())
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.updatedAt").exists());
    }

    @Test
    @DisplayName("ORG-02: Create organization without description succeeds")
    void shouldCreateOrganizationWithoutDescription() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateOrganizationRequest.builder()
                                        .name("No Desc Org")
                                        .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("No Desc Org"));
    }

    @Test
    @DisplayName("ORG-03: Create organization with missing name returns 400")
    void shouldRejectOrganizationWithMissingName() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\": \"no name\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("ORG-04: BVA - Organization name min boundary (3 chars) accepted")
    void shouldAcceptOrganizationNameMinBoundary() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateOrganizationRequest.builder().name("abc").build())))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("ORG-05: BVA - Organization name max boundary (100 chars) accepted")
    void shouldAcceptOrganizationNameMaxBoundary() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateOrganizationRequest.builder().name("a".repeat(100)).build())))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("ORG-06: BVA - Organization name below min (2 chars) rejected")
    void shouldRejectOrganizationNameBelowMin() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateOrganizationRequest.builder().name("ab").build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("ORG-07: BVA - Organization name above max (101 chars) rejected")
    void shouldRejectOrganizationNameAboveMax() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateOrganizationRequest.builder().name("a".repeat(101)).build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("ORG-08: BVA - Organization description above max (1001 chars) rejected")
    void shouldRejectOrganizationDescriptionAboveMax() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateOrganizationRequest.builder()
                                        .name("Valid Org")
                                        .description("a".repeat(1001))
                                        .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("ORG-09: List organizations returns only orgs the caller belongs to")
    void shouldListOnlyCallerOrganizations() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String otherToken = registerAndLogin("other", "password");

        createOrganization(ownerToken, "Owner Org", null);
        createOrganization(otherToken, "Other Org", null);

        mockMvc.perform(get("/organizations")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Owner Org"));
    }

    @Test
    @DisplayName("ORG-10: Get organization by ID returns correct data")
    void shouldGetOrganizationById() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "My Org", "My Description");

        mockMvc.perform(get("/organizations/{orgId}", orgId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orgId.toString()))
                .andExpect(jsonPath("$.name").value("My Org"))
                .andExpect(jsonPath("$.description").value("My Description"));
    }

    @Test
    @DisplayName("ORG-11: Get organization by non-existent ID returns 404")
    void shouldReturn404ForNonExistentOrg() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(get("/organizations/{orgId}", UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("ORG-12: Update organization name and description")
    void shouldUpdateOrganization() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Old Name", "Old Desc");

        mockMvc.perform(patch("/organizations/{orgId}", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateOrganizationRequest.builder()
                                        .name("New Name")
                                        .description("New Desc")
                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New Name"))
                .andExpect(jsonPath("$.description").value("New Desc"));
    }

    @Test
    @DisplayName("ORG-13: Delete organization with correct name confirmation")
    void shouldDeleteOrganizationWithCorrectConfirmation() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Delete Me", null);

        mockMvc.perform(post("/organizations/{orgId}/delete", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                DeleteOrganizationRequest.builder()
                                        .confirmOrganizationName("Delete Me")
                                        .build())))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("ORG-14: Delete organization with wrong name confirmation returns 400")
    void shouldRejectDeleteWithWrongOrgName() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "My Org", null);

        mockMvc.perform(post("/organizations/{orgId}/delete", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                DeleteOrganizationRequest.builder()
                                        .confirmOrganizationName("Wrong Name")
                                        .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("ORG-15: Creator is auto-enrolled as OWNER on creation")
    void shouldAutoEnrollCreatorAsOrgOwner() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "My Org", null);

        mockMvc.perform(get("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].role").value("OWNER"));
    }

    // ═════════════════════════════════════════════════════════════════════
    // ORGANIZATION MEMBERS
    // ═════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("ORG-MEM-01: Add member by email returns 201")
    void shouldAddOrgMemberByEmail() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("newmember", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrUpdateOrganizationMemberRequest.builder()
                                        .email(emailOf("newmember"))
                                        .role(OrganizationMemberRole.MEMBER)
                                        .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("MEMBER"));
    }

    @Test
    @DisplayName("ORG-MEM-02: Add member by username returns 201")
    void shouldAddOrgMemberByUsername() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("newmember", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrUpdateOrganizationMemberRequest.builder()
                                        .username("newmember")
                                        .role(OrganizationMemberRole.MEMBER)
                                        .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("MEMBER"));
    }

    @Test
    @DisplayName("ORG-MEM-03: Add duplicate member returns 409")
    void shouldRejectDuplicateOrgMember() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("member", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        addOrgMember(ownerToken, orgId, emailOf("member"), OrganizationMemberRole.MEMBER);

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrUpdateOrganizationMemberRequest.builder()
                                        .email(emailOf("member"))
                                        .role(OrganizationMemberRole.MEMBER)
                                        .build())))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("ORG-MEM-04: Add member with OWNER role returns 400")
    void shouldRejectAddingMemberWithOwnerRole() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("newmember", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrUpdateOrganizationMemberRequest.builder()
                                        .email(emailOf("newmember"))
                                        .role(OrganizationMemberRole.OWNER)
                                        .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("ORG-MEM-05: Add member with neither email nor username returns 400")
    void shouldRejectAddMemberWithNoIdentifier() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrUpdateOrganizationMemberRequest.builder()
                                        .role(OrganizationMemberRole.MEMBER)
                                        .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("ORG-MEM-06: Update member role")
    void shouldUpdateOrgMemberRole() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("member", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        addOrgMember(ownerToken, orgId, emailOf("member"), OrganizationMemberRole.MEMBER);
        UUID memberId = getUserId("member");

        mockMvc.perform(patch("/organizations/{orgId}/members/{userId}", orgId, memberId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrUpdateOrganizationMemberRequest.builder()
                                        .email(emailOf("member"))
                                        .role(OrganizationMemberRole.ADMIN)
                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    @DisplayName("ORG-MEM-07: Remove member returns 204")
    void shouldRemoveOrgMember() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("member", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        addOrgMember(ownerToken, orgId, emailOf("member"), OrganizationMemberRole.MEMBER);
        UUID memberId = getUserId("member");

        mockMvc.perform(delete("/organizations/{orgId}/members/{userId}", orgId, memberId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("ORG-MEM-08: Cannot remove the last owner")
    void shouldRejectRemovalOfOwner() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID ownerId = getUserId("owner");

        mockMvc.perform(delete("/organizations/{orgId}/members/{userId}", orgId, ownerId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("ORG-MEM-09: Cannot remove self (non-owner)")
    void shouldRejectSelfRemoval() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String memberToken = registerAndLogin("member", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        addOrgMember(ownerToken, orgId, emailOf("member"), OrganizationMemberRole.MEMBER);
        UUID memberId = getUserId("member");

        mockMvc.perform(delete("/organizations/{orgId}/members/{userId}", orgId, memberId)
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ORG-MEM-10: Transfer ownership")
    void shouldTransferOwnership() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("newowner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        addOrgMember(ownerToken, orgId, emailOf("newowner"), OrganizationMemberRole.ADMIN);
        UUID newOwnerId = getUserId("newowner");

        mockMvc.perform(post("/organizations/{orgId}/members/transfer-ownership/{userId}", orgId, newOwnerId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("ORG-MEM-11: Non-owner cannot transfer ownership")
    void shouldForbidNonOwnerFromTransferringOwnership() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String adminToken = registerAndLogin("admin", "password");
        registerAndLogin("target", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        addOrgMember(ownerToken, orgId, emailOf("admin"), OrganizationMemberRole.ADMIN);
        addOrgMember(ownerToken, orgId, emailOf("target"), OrganizationMemberRole.MEMBER);
        UUID targetId = getUserId("target");

        mockMvc.perform(post("/organizations/{orgId}/members/transfer-ownership/{userId}", orgId, targetId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ORG-MEM-12: List all members with roles")
    void shouldListAllMembersWithRoles() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("member", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        addOrgMember(ownerToken, orgId, emailOf("member"), OrganizationMemberRole.MEMBER);

        mockMvc.perform(get("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("ORG-MEM-13: Non-member cannot list org members")
    void shouldForbidNonMemberFromListingOrgMembers() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String outsiderToken = registerAndLogin("outsider", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(get("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
    }

    // ═════════════════════════════════════════════════════════════════════
    // PROJECT CRUD
    // ═════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("PROJ-01: Create project returns 201 with correct fields")
    void shouldCreateProjectAndVerifyFields() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder()
                                        .name("My Project")
                                        .description("A test project")
                                        .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.name").value("My Project"))
                .andExpect(jsonPath("$.description").value("A test project"))
                .andExpect(jsonPath("$.organizationId").value(orgId.toString()))
                .andExpect(jsonPath("$.createdAt").exists());
    }

    @Test
    @DisplayName("PROJ-02: Create project without description succeeds")
    void shouldCreateProjectWithoutDescription() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder()
                                        .name("Simple Project")
                                        .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Simple Project"));
    }

    @Test
    @DisplayName("PROJ-03: Create public project")
    void shouldCreatePublicProject() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Public Project\", \"isPublic\": true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isPublic").value(true));
    }

    @Test
    @DisplayName("PROJ-04: Create project with missing name returns 400")
    void shouldRejectProjectWithMissingName() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\": \"no name\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PROJ-05: BVA - Project name min boundary (3 chars) accepted")
    void shouldAcceptProjectNameMinBoundary() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder().name("abc").build())))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("PROJ-06: BVA - Project name max boundary (100 chars) accepted")
    void shouldAcceptProjectNameMaxBoundary() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder().name("a".repeat(100)).build())))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("PROJ-07: BVA - Project name below min (2 chars) rejected")
    void shouldRejectProjectNameBelowMin() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder().name("ab").build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PROJ-08: BVA - Project name above max (101 chars) rejected")
    void shouldRejectProjectNameAboveMax() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder().name("a".repeat(101)).build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PROJ-09: List projects in organization")
    void shouldListProjectsInOrganization() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        createProject(ownerToken, orgId, "Project One", null, false);
        createProject(ownerToken, orgId, "Project Two", null, false);

        mockMvc.perform(get("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("PROJ-10: List projects returns empty list when no projects")
    void shouldReturnEmptyListWhenNoProjects() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(get("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("PROJ-11: Get project by ID returns correct data")
    void shouldGetProjectById() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", "Description", false);

        mockMvc.perform(get("/projects/{projectId}", projectId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(projectId.toString()))
                .andExpect(jsonPath("$.name").value("My Project"));
    }

    @Test
    @DisplayName("PROJ-12: Get non-existent project returns 404")
    void shouldReturn404ForNonExistentProject() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");

        mockMvc.perform(get("/projects/{projectId}", UUID.randomUUID())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PROJ-13: Update project name and description")
    void shouldUpdateProject() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "Old Name", "Old Desc", false);

        mockMvc.perform(patch("/projects/{projectId}", projectId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateProjectRequest.builder()
                                        .name("New Name")
                                        .description("New Desc")
                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New Name"))
                .andExpect(jsonPath("$.description").value("New Desc"));
    }

    @Test
    @DisplayName("PROJ-14: Partial update of project (only name)")
    void shouldUpdateProjectPartially() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "Old Name", "Keep This Desc", false);

        mockMvc.perform(patch("/projects/{projectId}", projectId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateProjectRequest.builder()
                                        .name("New Name")
                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New Name"));
    }

    @Test
    @DisplayName("PROJ-15: Delete project with correct name confirmation")
    void shouldDeleteProjectWithCorrectConfirmation() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "Delete Me", null, false);

        mockMvc.perform(post("/projects/{projectId}/delete", projectId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                DeleteProjectRequest.builder()
                                        .confirmProjectName("Delete Me")
                                        .build())))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("PROJ-16: Delete project with wrong name confirmation returns 400")
    void shouldRejectDeleteProjectWithWrongName() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", null, false);

        mockMvc.perform(post("/projects/{projectId}/delete", projectId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                DeleteProjectRequest.builder()
                                        .confirmProjectName("Wrong Name")
                                        .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PROJ-17: Delete non-existent project returns 404")
    void shouldReturn404WhenDeletingNonExistentProject() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");

        mockMvc.perform(post("/projects/{projectId}/delete", UUID.randomUUID())
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                DeleteProjectRequest.builder()
                                        .confirmProjectName("anything")
                                        .build())))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PROJ-18: Create project under non-existent org returns 404")
    void shouldReturn404WhenCreatingProjectUnderNonExistentOrg() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");

        mockMvc.perform(post("/organizations/{orgId}/projects", UUID.randomUUID())
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder().name("Some Project").build())))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PROJ-19: Non-member cannot list projects")
    void shouldRejectNonMemberListingProjects() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String outsiderToken = registerAndLogin("outsider", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);

        mockMvc.perform(get("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PROJ-20: Non-member cannot access a private project")
    void shouldRejectNonMemberAccessToPrivateProject() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String outsiderToken = registerAndLogin("outsider", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "Private Project", null, false);

        mockMvc.perform(get("/projects/{projectId}", projectId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
    }

    // ═════════════════════════════════════════════════════════════════════
    // PROJECT MEMBERS
    // ═════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("PROJ-MEM-01: Creator is auto-enrolled as project OWNER")
    void shouldAutoEnrollCreatorAsProjectOwner() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", null, false);

        mockMvc.perform(get("/projects/{projectId}/members", projectId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].projectRole").value("OWNER"));
    }

    @Test
    @DisplayName("PROJ-MEM-02: Add project member by email returns 201")
    void shouldAddProjectMemberByEmail() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("dev", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", null, false);

        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddProjectMemberRequest.builder()
                                        .email(emailOf("dev"))
                                        .role(ProjectRole.CONTRIBUTOR)
                                        .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.projectRole").value("CONTRIBUTOR"));
    }

    @Test
    @DisplayName("PROJ-MEM-03: Add duplicate project member returns 409")
    void shouldRejectDuplicateProjectMember() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("dev", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", null, false);
        addProjectMember(ownerToken, projectId, emailOf("dev"), ProjectRole.VIEWER);

        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddProjectMemberRequest.builder()
                                        .email(emailOf("dev"))
                                        .role(ProjectRole.VIEWER)
                                        .build())))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("PROJ-MEM-04: Add project member with OWNER role returns 400")
    void shouldRejectAddingProjectMemberWithOwnerRole() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("dev", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", null, false);

        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddProjectMemberRequest.builder()
                                        .email(emailOf("dev"))
                                        .role(ProjectRole.OWNER)
                                        .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PROJ-MEM-05: Update project member role")
    void shouldUpdateProjectMemberRole() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("dev", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", null, false);
        addProjectMember(ownerToken, projectId, emailOf("dev"), ProjectRole.VIEWER);
        UUID devUserId = getUserId("dev");

        mockMvc.perform(patch("/projects/{projectId}/members/{userId}", projectId, devUserId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateProjectMemberRoleRequest.builder()
                                        .role(ProjectRole.CONTRIBUTOR)
                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectRole").value("CONTRIBUTOR"));
    }

    @Test
    @DisplayName("PROJ-MEM-06: Update project member role to OWNER returns 400")
    void shouldRejectUpdateProjectMemberRoleToOwner() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("dev", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", null, false);
        addProjectMember(ownerToken, projectId, emailOf("dev"), ProjectRole.CONTRIBUTOR);
        UUID devUserId = getUserId("dev");

        mockMvc.perform(patch("/projects/{projectId}/members/{userId}", projectId, devUserId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateProjectMemberRoleRequest.builder()
                                        .role(ProjectRole.OWNER)
                                        .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PROJ-MEM-07: List project members")
    void shouldListProjectMembers() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("dev1", "password");
        registerAndLogin("dev2", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", null, false);

        addProjectMember(ownerToken, projectId, emailOf("dev1"), ProjectRole.CONTRIBUTOR);
        addProjectMember(ownerToken, projectId, emailOf("dev2"), ProjectRole.VIEWER);

        mockMvc.perform(get("/projects/{projectId}/members", projectId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3)); // owner + 2 members
    }

    @Test
    @DisplayName("PROJ-MEM-08: Remove project member returns 204")
    void shouldRemoveProjectMember() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("dev", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", null, false);
        addProjectMember(ownerToken, projectId, emailOf("dev"), ProjectRole.CONTRIBUTOR);
        UUID devUserId = getUserId("dev");

        mockMvc.perform(delete("/projects/{projectId}/members/{userId}", projectId, devUserId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("PROJ-MEM-09: Remove non-existent project member returns 404")
    void shouldReturn404WhenRemovingNonExistentProjectMember() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", null, false);

        mockMvc.perform(delete("/projects/{projectId}/members/{userId}", projectId, UUID.randomUUID())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PROJ-MEM-10: Cannot remove project owner")
    void shouldRejectRemovingProjectOwner() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", null, false);
        UUID ownerUserId = getUserId("owner");

        mockMvc.perform(delete("/projects/{projectId}/members/{userId}", projectId, ownerUserId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PROJ-MEM-11: Add project member with missing role returns 400")
    void shouldRejectAddProjectMemberWithMissingRole() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("dev", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", null, false);

        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"" + emailOf("dev") + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PROJ-MEM-12: Viewer cannot add project members")
    void shouldForbidViewerFromAddingProjectMembers() throws Exception {
        String ownerToken  = registerAndLogin("owner",  "password");
        String viewerToken = registerAndLogin("viewer", "password");
        registerAndLogin("target", "password");
        UUID orgId = createOrganization(ownerToken, "My Org", null);
        UUID projectId = createProject(ownerToken, orgId, "My Project", null, false);
        addProjectMember(ownerToken, projectId, emailOf("viewer"), ProjectRole.VIEWER);

        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                        .header("Authorization", "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddProjectMemberRequest.builder()
                                        .email(emailOf("target"))
                                        .role(ProjectRole.CONTRIBUTOR)
                                        .build())))
                .andExpect(status().isForbidden());
    }

    // ═════════════════════════════════════════════════════════════════════
    // REPOS
    // ═════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("REPO-01: Connect repo to project returns 201 with repositoryId")
    void shouldConnectRepoToProject() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);

        mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                ConnectRepoRequest.builder()
                                        .provider(RepoProvider.GITHUB)
                                        .repositoryUrl(repoUrl(RepoProvider.GITHUB, "octo/repo"))
                                        .accessToken(TEST_ACCESS_TOKEN)
                                        .defaultBranch("main")
                                        .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.repositoryId").exists());
    }

    @Test
    @DisplayName("REPO-02: Connecting same repo to a second project reuses the same Repo entity")
    void shouldReuseSameRepoEntityWhenConnectedToSecondProject() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID project1Id = createProject(token, orgId, "Project One", null, false);
        UUID project2Id = createProject(token, orgId, "Project Two", null, false);

        UUID firstRepoId = connectRepo(token, project1Id, RepoProvider.GITHUB, "shared/repo", "main");

        MvcResult result = mockMvc.perform(post("/projects/{projectId}/repos", project2Id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                ConnectRepoRequest.builder()
                                        .provider(RepoProvider.GITHUB)
                                        .repositoryUrl(repoUrl(RepoProvider.GITHUB, "shared/repo"))
                                        .accessToken(TEST_ACCESS_TOKEN)
                                        .defaultBranch("main")
                                        .build())))
                .andExpect(status().isCreated())
                .andReturn();

        UUID secondRepoId = UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString())
                        .get("repositoryId").asText());

        assert firstRepoId.equals(secondRepoId) : "Same Repo entity must be reused";
    }

    @Test
    @DisplayName("REPO-03: Connecting same repo twice to the same project returns 409")
    void shouldReturn409WhenConnectingSameRepoTwiceToSameProject() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);

        connectRepo(token, projectId, RepoProvider.GITHUB, "octo/repo", "main");

        mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                ConnectRepoRequest.builder()
                                        .provider(RepoProvider.GITHUB)
                                        .repositoryUrl(repoUrl(RepoProvider.GITHUB, "octo/repo"))
                                        .accessToken(TEST_ACCESS_TOKEN)
                                        .defaultBranch("main")
                                        .build())))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("REPO-04: Connecting repo already owned by different organization returns 403")
    void shouldRejectConnectingRepoAcrossOrganizations() throws Exception {
        String token = registerAndLogin("owner", "password");

        UUID org1Id = createOrganization(token, "Org One", null);
        UUID proj1Id = createProject(token, org1Id, "Project One", null, false);
        connectRepo(token, proj1Id, RepoProvider.GITHUB, "shared/repo", "main");

        UUID org2Id = createOrganization(token, "Org Two", null);
        UUID proj2Id = createProject(token, org2Id, "Project Two", null, false);

        mockMvc.perform(post("/projects/{projectId}/repos", proj2Id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                ConnectRepoRequest.builder()
                                        .provider(RepoProvider.GITHUB)
                                        .repositoryUrl(repoUrl(RepoProvider.GITHUB, "shared/repo"))
                                        .accessToken(TEST_ACCESS_TOKEN)
                                        .defaultBranch("main")
                                        .build())))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("REPO-05: Connect repo with invalid URL (not a URL) returns 400")
    void shouldRejectRepoWithInvalidUrl() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);

        mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                ConnectRepoRequest.builder()
                                        .provider(RepoProvider.GITHUB)
                                        .repositoryUrl("not-a-url")
                                        .accessToken(TEST_ACCESS_TOKEN)
                                        .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("REPO-06: Connect repo with missing provider returns 400")
    void shouldRejectRepoWithMissingProvider() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);

        mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"repositoryUrl\": \"https://github.com/owner/repo\", \"accessToken\": \"tok\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("REPO-07: Connect repo with missing repositoryUrl returns 400")
    void shouldRejectRepoWithMissingRepositoryUrl() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);

        mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\": \"GITHUB\", \"accessToken\": \"tok\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("REPO-08: List repos linked to a project returns all connected repos")
    void shouldListReposLinkedToProject() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);

        connectRepo(token, projectId, RepoProvider.GITHUB, "owner/repo-one", "main");
        connectRepo(token, projectId, RepoProvider.GITLAB, "owner/repo-two", "main");

        mockMvc.perform(get("/projects/{projectId}/repos", projectId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("REPO-09: List repos returns empty list when no repos connected")
    void shouldReturnEmptyListWhenNoReposLinked() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);

        mockMvc.perform(get("/projects/{projectId}/repos", projectId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("REPO-10: Get repo by project+repoId returns correct fields")
    void shouldGetRepoById() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);
        UUID repoId = connectRepo(token, projectId, RepoProvider.GITHUB, "owner/repo", "main");

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("GITHUB"))
                .andExpect(jsonPath("$.defaultBranch").value("main"));
    }

    @Test
    @DisplayName("REPO-11: Update repo default branch")
    void shouldUpdateRepoDefaultBranch() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);
        UUID repoId = connectRepo(token, projectId, RepoProvider.GITHUB, "owner/repo", "main");

        mockMvc.perform(patch("/projects/{projectId}/repos/{repoId}", projectId, repoId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateRepoRequest.builder()
                                        .defaultBranch("develop")
                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultBranch").value("develop"));
    }

    @Test
    @DisplayName("REPO-12: Delete (disconnect) repo from project removes the link but not the repo if linked elsewhere")
    void shouldDisconnectRepoFromProjectWithoutDeletingIt() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID proj1Id = createProject(token, orgId, "Project One", null, false);
        UUID proj2Id = createProject(token, orgId, "Project Two", null, false);

        UUID repoId = connectRepo(token, proj1Id, RepoProvider.GITHUB, "owner/repo", "main");
        connectRepo(token, proj2Id, RepoProvider.GITHUB, "owner/repo", "main");

        mockMvc.perform(delete("/projects/{projectId}/repos/{repoId}", proj1Id, repoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/projects/{projectId}/repos/{repoId}", proj2Id, repoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/projects/{projectId}/repos", proj1Id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("REPO-13: Disconnect repo not linked to the given project returns 404")
    void shouldReturn404WhenDisconnectingUnlinkedRepo() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);
        UUID repoId = connectRepo(token, projectId, RepoProvider.GITHUB, "owner/repo", "main");

        UUID otherProjectId = createProject(token, orgId, "Other Project", null, false);

        mockMvc.perform(delete("/projects/{projectId}/repos/{repoId}", otherProjectId, repoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    // ═════════════════════════════════════════════════════════════════════
    // SECURITY: unauthenticated access
    // ═════════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("SEC-01: Unauthenticated request to organizations returns 403")
    void shouldRejectUnauthenticatedOrgRequest() throws Exception {
        mockMvc.perform(get("/organizations"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("SEC-02: Unauthenticated request to create organization returns 403")
    void shouldRejectUnauthenticatedCreateOrg() throws Exception {
        mockMvc.perform(post("/organizations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateOrganizationRequest.builder().name("Org").build())))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("SEC-03: Invalid JWT token returns 403")
    void shouldRejectInvalidJwtToken() throws Exception {
        mockMvc.perform(get("/organizations")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isForbidden());
    }

    // ═════════════════════════════════════════════════════════════════════
    // HELPERS
    // ═════════════════════════════════════════════════════════════════════

    private String registerAndLogin(String username, String password) throws Exception {
        RegisterRequest register = new RegisterRequest();
        register.setUsername(username);
        register.setPassword(password);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isOk());

        // Set email on the user so email-based lookups work
        User user = userRepository.findByUsername(username).orElseThrow();
        user.setEmail(emailOf(username));
        userRepository.save(user);

        LoginRequest login = new LoginRequest();
        login.setUsername(username);
        login.setPassword(password);

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken").asText();
    }

    private UUID createOrganization(String token, String name, String description) throws Exception {
        CreateOrganizationRequest.CreateOrganizationRequestBuilder builder =
                CreateOrganizationRequest.builder().name(name);
        if (description != null) builder.description(description);

        MvcResult result = mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(builder.build())))
                .andExpect(status().isCreated())
                .andReturn();

        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString())
                        .get("id").asText());
    }

    private UUID createProject(String token, UUID orgId, String name, String description,
                               boolean isPublic) throws Exception {
        CreateProjectRequest.CreateProjectRequestBuilder builder =
                CreateProjectRequest.builder().name(name).isPublic(isPublic);
        if (description != null) builder.description(description);

        MvcResult result = mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(builder.build())))
                .andExpect(status().isCreated())
                .andReturn();

        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString())
                        .get("id").asText());
    }

    private void addOrgMember(String token, UUID orgId, String email,
                              OrganizationMemberRole role) throws Exception {
        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrUpdateOrganizationMemberRequest.builder()
                                        .email(email)
                                        .role(role)
                                        .build())))
                .andExpect(status().isCreated());
    }

    private void addProjectMember(String token, UUID projectId, String email,
                                  ProjectRole role) throws Exception {
        mockMvc.perform(post("/projects/{projectId}/members", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddProjectMemberRequest.builder()
                                        .email(email)
                                        .role(role)
                                        .build())))
                .andExpect(status().isCreated());
    }

    private UUID connectRepo(String token, UUID projectId, RepoProvider provider,
                             String slug, String branch) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                ConnectRepoRequest.builder()
                                        .provider(provider)
                                        .repositoryUrl(repoUrl(provider, slug))
                                        .accessToken(TEST_ACCESS_TOKEN)
                                        .defaultBranch(branch)
                                        .build())))
                .andExpect(status().isCreated())
                .andReturn();

        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString())
                        .get("repositoryId").asText());
    }

    private String emailOf(String username) {
        return username + "@test.local";
    }

    private UUID getUserId(String username) {
        return userRepository.findByUsername(username).orElseThrow().getId();
    }

    private String repoUrl(RepoProvider provider, String slug) {
        return switch (provider) {
            case GITHUB -> "https://github.com/" + slug;
            case GITLAB -> "https://gitlab.com/" + slug;
            case AZURE_DEVOPS -> "https://dev.azure.com/" + slug;
            case BITBUCKET -> "https://bitbucket.org/" + slug;
        };
    }
}
