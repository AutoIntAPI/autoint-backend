package io.autoint.intergration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.autoint.enums.OrgRole;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.RepoProvider;
import io.autoint.model.dto.request.AddOrganizationMemberRequest;
import io.autoint.model.dto.request.ConnectRepoRequest;
import io.autoint.model.dto.request.CreateOrganizationRequest;
import io.autoint.model.dto.request.CreateProjectRequest;
import io.autoint.model.dto.request.DeleteOrganizationRequest;
import io.autoint.model.dto.request.DeleteProjectRequest;
import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RegisterRequest;
import io.autoint.model.dto.request.SetProjectMemberRequest;
import io.autoint.model.dto.request.UpdateOrganizationMemberRoleRequest;
import io.autoint.model.dto.request.UpdateOrganizationRequest;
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

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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

    @BeforeEach
    void cleanDatabase() {
        projectRepoRepository.deleteAll();
        projectMemberRepository.deleteAll();
        projectRepository.deleteAll();
        repoRepository.deleteAll();
        organizationMemberRepository.deleteAll();
        organizationRepository.deleteAll();
        userRepository.deleteAll();
    }

    // ─────────────────────────────────────────────
    // ORGANIZATION TESTS
    // ─────────────────────────────────────────────

    @Test
    @DisplayName("ORG-01: Create organization and verify response fields")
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
                .andExpect(jsonPath("$.memberCount").value(1))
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
                                CreateOrganizationRequest.builder()
                                        .name("abc")
                                        .build())))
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
                                CreateOrganizationRequest.builder()
                                        .name("a".repeat(100))
                                        .build())))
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
                                CreateOrganizationRequest.builder()
                                        .name("ab")
                                        .build())))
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
                                CreateOrganizationRequest.builder()
                                        .name("a".repeat(101))
                                        .build())))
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
    @DisplayName("ORG-09: List organizations returns only orgs the user belongs to")
        // ⚠️ REVIEW LATER: asserts myRole = ORG_OWNER — revisit once roles are finalised
    void shouldListOnlyMyOrganizations() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String otherToken = registerAndLogin("other", "password");

        createOrganization(ownerToken, "My Org", null);
        createOrganization(otherToken, "Other Org", null);

        mockMvc.perform(get("/organizations")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("My Org"))
                .andExpect(jsonPath("$[0].myRole").value("ORG_OWNER"));
    }

    @Test
    @DisplayName("ORG-10: List organizations returns empty list when user has none")
    void shouldReturnEmptyListWhenNoOrganizations() throws Exception {
        String token = registerAndLogin("loner", "password");

        mockMvc.perform(get("/organizations")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("ORG-11: Get organization by ID returns correct fields")
    void shouldGetOrganizationById() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Get Org", "desc");

        mockMvc.perform(get("/organizations/{id}", orgId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orgId.toString()))
                .andExpect(jsonPath("$.name").value("Get Org"))
                .andExpect(jsonPath("$.description").value("desc"))
                .andExpect(jsonPath("$.memberCount").value(1))
                .andExpect(jsonPath("$.createdBy").exists());
    }

    @Test
    @DisplayName("ORG-12: Get organization that does not exist returns 404")
    void shouldReturn404ForNonExistentOrganization() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(get("/organizations/{id}", UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("ORG-13: Update organization name and description")
    void shouldUpdateOrganization() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Old Name", "old desc");

        mockMvc.perform(patch("/organizations/{id}", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateOrganizationRequest.builder()
                                        .name("New Name")
                                        .description("new desc")
                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New Name"))
                .andExpect(jsonPath("$.description").value("new desc"));
    }

    @Test
    @DisplayName("ORG-14: Update organization with only name (partial PATCH)")
    void shouldUpdateOrganizationPartially() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Old Name", "keep this desc");

        mockMvc.perform(patch("/organizations/{id}", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateOrganizationRequest.builder()
                                        .name("New Name Only")
                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New Name Only"))
                .andExpect(jsonPath("$.description").value("keep this desc"));
    }

    @Test
    @DisplayName("ORG-15: Update organization with invalid name returns 400")
    void shouldRejectUpdateWithInvalidName() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Valid Org", null);

        mockMvc.perform(patch("/organizations/{id}", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateOrganizationRequest.builder()
                                        .name("ab")
                                        .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("ORG-16: Delete organization with correct name confirmation succeeds")
    void shouldDeleteOrganizationWithCorrectConfirmation() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Bye Org", null);

        mockMvc.perform(post("/organizations/{id}/delete", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                DeleteOrganizationRequest.builder()
                                        .confirmOrganizationName("Bye Org")
                                        .reason("done")
                                        .build())))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/organizations/{id}", orgId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("ORG-17: Delete organization with wrong name confirmation returns 400")
    void shouldRejectDeleteWithWrongNameConfirmation() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Real Org", null);

        mockMvc.perform(post("/organizations/{id}/delete", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                DeleteOrganizationRequest.builder()
                                        .confirmOrganizationName("Wrong Name")
                                        .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("ORG-18: Delete organization that does not exist returns 404")
    void shouldReturn404WhenDeletingNonExistentOrganization() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(post("/organizations/{id}/delete", UUID.randomUUID())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                DeleteOrganizationRequest.builder()
                                        .confirmOrganizationName("anything")
                                        .build())))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("ORG-19: Delete organization cascades and deletes its projects")
    void shouldCascadeDeleteProjectsOnOrgDelete() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Cascade Org", null);
        UUID projectId = createProject(token, orgId, "Child Project", null, false);

        mockMvc.perform(post("/organizations/{id}/delete", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                DeleteOrganizationRequest.builder()
                                        .confirmOrganizationName("Cascade Org")
                                        .build())))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/projects/{projectId}", projectId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("ORG-20: Unauthenticated request to organizations returns 403")
    void shouldRejectUnauthenticatedOrganizationAccess() throws Exception {
        mockMvc.perform(get("/organizations"))
                .andExpect(status().isForbidden());
    }

    // ─────────────────────────────────────────────
    // ORGANIZATION MEMBER TESTS
    // ─────────────────────────────────────────────

    @Test
    @DisplayName("MEM-01: Add member to organization succeeds")
        // ⚠️ REVIEW LATER: uses OrgRole.DEVELOPER — revisit once roles are finalised
    void shouldAddMemberToOrganization() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String memberToken = registerAndLogin("newmember", "password");
        String memberEmail = getEmailForUser("newmember");

        UUID orgId = createOrganization(ownerToken, "Member Org", null);

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrganizationMemberRequest.builder()
                                        .email(memberEmail)
                                        .role(OrgRole.DEVELOPER)
                                        .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.memberId").exists())
                .andExpect(jsonPath("$.organizationId").value(orgId.toString()))
                .andExpect(jsonPath("$.email").value(memberEmail))
                .andExpect(jsonPath("$.role").value("DEVELOPER"));
    }

    @Test
    @DisplayName("MEM-02: Add member that does not exist in system returns 404")
    void shouldReturn404WhenAddingNonExistentUser() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org", null);

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrganizationMemberRequest.builder()
                                        .email("ghost@nowhere.com")
                                        .role(OrgRole.DEVELOPER)
                                        .build())))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("MEM-03: Add member already in organization returns 409")
        // ⚠️ REVIEW LATER: uses OrgRole.DEVELOPER — revisit once roles are finalised
    void shouldReturn409WhenAddingDuplicateMember() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("newmember", "password");
        String memberEmail = getEmailForUser("newmember");

        UUID orgId = createOrganization(ownerToken, "Org", null);
        addOrgMember(ownerToken, orgId, memberEmail, OrgRole.DEVELOPER);

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrganizationMemberRequest.builder()
                                        .email(memberEmail)
                                        .role(OrgRole.DEVELOPER)
                                        .build())))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("MEM-04: List organization members returns all members")
        // ⚠️ REVIEW LATER: uses OrgRole.DEVELOPER — revisit once roles are finalised
    void shouldListOrganizationMembers() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("member1", "password");
        String member1Email = getEmailForUser("member1");

        UUID orgId = createOrganization(ownerToken, "Org", null);
        addOrgMember(ownerToken, orgId, member1Email, OrgRole.DEVELOPER);

        mockMvc.perform(get("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("MEM-05: Update organization member role succeeds")
        // ⚠️ REVIEW LATER: promotes DEVELOPER to ORG_ADMIN — revisit once roles are finalised
    void shouldUpdateOrganizationMemberRole() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("member1", "password");
        String memberEmail = getEmailForUser("member1");

        UUID orgId = createOrganization(ownerToken, "Org", null);
        addOrgMember(ownerToken, orgId, memberEmail, OrgRole.DEVELOPER);
        UUID memberUserId = getMemberUserId(ownerToken, orgId, memberEmail);

        mockMvc.perform(put("/organizations/{orgId}/members/{userId}", orgId, memberUserId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateOrganizationMemberRoleRequest.builder()
                                        .role(OrgRole.ORG_ADMIN)
                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ORG_ADMIN"));
    }

    @Test
    @DisplayName("MEM-06: Remove organization member succeeds")
        // ⚠️ REVIEW LATER: removes a DEVELOPER — revisit once roles are finalised
    void shouldRemoveOrganizationMember() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("member1", "password");
        String memberEmail = getEmailForUser("member1");

        UUID orgId = createOrganization(ownerToken, "Org", null);
        addOrgMember(ownerToken, orgId, memberEmail, OrgRole.DEVELOPER);
        UUID memberUserId = getMemberUserId(ownerToken, orgId, memberEmail);

        mockMvc.perform(delete("/organizations/{orgId}/members/{userId}", orgId, memberUserId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("MEM-07: Remove organization member that does not exist returns 404")
    void shouldReturn404WhenRemovingNonExistentMember() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org", null);

        mockMvc.perform(delete("/organizations/{orgId}/members/{userId}", orgId, UUID.randomUUID())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("MEM-08: DEVELOPER cannot add members to organization")
        // ⚠️ REVIEW LATER: asserts DEVELOPER is forbidden — revisit once roles are finalised
    void shouldRejectDeveloperAddingOrgMember() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String devToken = registerAndLogin("dev", "password");
        registerAndLogin("target", "password");

        String devEmail = getEmailForUser("dev");
        String targetEmail = getEmailForUser("target");

        UUID orgId = createOrganization(ownerToken, "Org", null);
        addOrgMember(ownerToken, orgId, devEmail, OrgRole.DEVELOPER);

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrganizationMemberRequest.builder()
                                        .email(targetEmail)
                                        .role(OrgRole.DEVELOPER)
                                        .build())))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("MEM-09: Add member with missing email returns 400")
    void shouldRejectAddMemberWithMissingEmail() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org", null);

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"DEVELOPER\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("MEM-10: Add member with missing role returns 400")
    void shouldRejectAddMemberWithMissingRole() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org", null);

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"someone@test.com\"}"))
                .andExpect(status().isBadRequest());
    }

    // ─────────────────────────────────────────────
    // PROJECT TESTS
    // ─────────────────────────────────────────────

    @Test
    @DisplayName("PROJ-01: Create project and verify response fields")
    void shouldCreateProjectAndVerifyFields() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder()
                                        .name("Alpha Project")
                                        .description("Initial project")
                                        .isPublic(false)
                                        .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.organizationId").value(orgId.toString()))
                .andExpect(jsonPath("$.name").value("Alpha Project"))
                .andExpect(jsonPath("$.description").value("Initial project"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.isPublic").value(false))
                .andExpect(jsonPath("$.createdBy").exists())
                .andExpect(jsonPath("$.createdAt").exists());
    }

    @Test
    @DisplayName("PROJ-02: Create project without description succeeds")
    void shouldCreateProjectWithoutDescription() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder()
                                        .name("No Desc Project")
                                        .build())))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("PROJ-03: Create public project")
    void shouldCreatePublicProject() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder()
                                        .name("Public Project")
                                        .isPublic(true)
                                        .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isPublic").value(true));
    }

    @Test
    @DisplayName("PROJ-04: Create project with missing name returns 400")
    void shouldRejectProjectWithMissingName() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\": \"no name\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PROJ-05: BVA - Project name min boundary (3 chars) accepted")
    void shouldAcceptProjectNameMinBoundary() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder()
                                        .name("abc")
                                        .build())))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("PROJ-06: BVA - Project name max boundary (100 chars) accepted")
    void shouldAcceptProjectNameMaxBoundary() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder()
                                        .name("a".repeat(100))
                                        .build())))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("PROJ-07: BVA - Project name below min (2 chars) rejected")
    void shouldRejectProjectNameBelowMin() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder()
                                        .name("ab")
                                        .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PROJ-08: BVA - Project name above max (101 chars) rejected")
    void shouldRejectProjectNameAboveMax() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);

        mockMvc.perform(post("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder()
                                        .name("a".repeat(101))
                                        .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PROJ-09: List projects in organization")
    void shouldListProjectsInOrganization() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);

        createProject(token, orgId, "Project One", null, false);
        createProject(token, orgId, "Project Two", null, false);

        mockMvc.perform(get("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("PROJ-10: List projects returns empty list when org has none")
    void shouldReturnEmptyListWhenNoProjects() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);

        mockMvc.perform(get("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("PROJ-11: Get project by ID returns correct fields")
    void shouldGetProjectById() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "My Project", "desc", false);

        mockMvc.perform(get("/projects/{projectId}", projectId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(projectId.toString()))
                .andExpect(jsonPath("$.name").value("My Project"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.isPublic").value(false))
                .andExpect(jsonPath("$.members").isArray());
    }

    @Test
    @DisplayName("PROJ-12: Get project that does not exist returns 404")
    void shouldReturn404ForNonExistentProject() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(get("/projects/{projectId}", UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PROJ-13: Update project name, description, active status and isPublic")
    void shouldUpdateProject() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Old Name", "old desc", false);

        mockMvc.perform(patch("/projects/{projectId}", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateProjectRequest.builder()
                                        .name("New Name")
                                        .description("new desc")
                                        .active(false)
                                        .isPublic(true)
                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New Name"))
                .andExpect(jsonPath("$.description").value("new desc"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.isPublic").value(true));
    }

    @Test
    @DisplayName("PROJ-14: Update project with partial fields (PATCH semantics)")
    void shouldUpdateProjectPartially() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Original", "keep desc", false);

        mockMvc.perform(patch("/projects/{projectId}", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateProjectRequest.builder()
                                        .name("Updated Name Only")
                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated Name Only"))
                .andExpect(jsonPath("$.description").value("keep desc"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    @DisplayName("PROJ-15: Delete project with correct name confirmation succeeds")
    void shouldDeleteProjectWithCorrectConfirmation() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Bye Project", null, false);

        mockMvc.perform(post("/projects/{projectId}/delete", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                DeleteProjectRequest.builder()
                                        .confirmProjectName("Bye Project")
                                        .reason("cleanup")
                                        .build())))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/projects/{projectId}", projectId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PROJ-16: Delete project with wrong name confirmation returns 400")
    void shouldRejectDeleteProjectWithWrongName() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Real Project", null, false);

        mockMvc.perform(post("/projects/{projectId}/delete", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                DeleteProjectRequest.builder()
                                        .confirmProjectName("Wrong Name")
                                        .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PROJ-17: Delete project that does not exist returns 404")
    void shouldReturn404WhenDeletingNonExistentProject() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(post("/projects/{projectId}/delete", UUID.randomUUID())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                DeleteProjectRequest.builder()
                                        .confirmProjectName("anything")
                                        .build())))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PROJ-18: Create project under non-existent organization returns 404")
    void shouldReturn404WhenCreatingProjectUnderNonExistentOrg() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(post("/organizations/{orgId}/projects", UUID.randomUUID())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder()
                                        .name("Ghost Project")
                                        .build())))
                .andExpect(status().isNotFound());
    }

    // ─────────────────────────────────────────────
    // PROJECT MEMBER TESTS
    // ─────────────────────────────────────────────

    @Test
    @DisplayName("PMEM-01: Set project member succeeds and returns membership")
        // ⚠️ REVIEW LATER: uses ProjectRole.CONTRIBUTOR and OrgRole.DEVELOPER — revisit once roles are finalised
    void shouldSetProjectMember() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("dev", "password");

        UUID orgId = createOrganization(ownerToken, "Org", null);
        UUID projectId = createProject(ownerToken, orgId, "Project", null, false);

        String devEmail = getEmailForUser("dev");
        addOrgMember(ownerToken, orgId, devEmail, OrgRole.DEVELOPER);
        UUID devUserId = getMemberUserId(ownerToken, orgId, devEmail);

        mockMvc.perform(put("/projects/{projectId}/members/{userId}", projectId, devUserId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                SetProjectMemberRequest.builder()
                                        .projectRole(ProjectRole.CONTRIBUTOR)
                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberId").exists())
                .andExpect(jsonPath("$.projectId").value(projectId.toString()))
                .andExpect(jsonPath("$.userId").value(devUserId.toString()))
                .andExpect(jsonPath("$.projectRole").value("CONTRIBUTOR"));
    }

    @Test
    @DisplayName("PMEM-02: Update existing project member role (idempotent PUT)")
        // ⚠️ REVIEW LATER: upgrades CONTRIBUTOR to MAINTAINER — revisit once roles are finalised TODO
    void shouldUpdateProjectMemberRole() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("dev", "password");

        UUID orgId = createOrganization(ownerToken, "Org", null);
        UUID projectId = createProject(ownerToken, orgId, "Project", null, false);

        String devEmail = getEmailForUser("dev");
        addOrgMember(ownerToken, orgId, devEmail, OrgRole.DEVELOPER);
        UUID devUserId = getMemberUserId(ownerToken, orgId, devEmail);

        setProjectMember(ownerToken, projectId, devUserId, ProjectRole.CONTRIBUTOR);

        mockMvc.perform(put("/projects/{projectId}/members/{userId}", projectId, devUserId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                SetProjectMemberRequest.builder()
                                        .projectRole(ProjectRole.PROJECT_ADMIN)
                                        .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectRole").value("MAINTAINER"));
    }

    @Test
    @DisplayName("PMEM-03: List project members returns all members")
        // ⚠️ REVIEW LATER: assigns CONTRIBUTOR and VIEWER roles — revisit once roles are finalised
    void shouldListProjectMembers() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("dev1", "password");
        registerAndLogin("dev2", "password");

        UUID orgId = createOrganization(ownerToken, "Org", null);
        UUID projectId = createProject(ownerToken, orgId, "Project", null, false);

        String dev1Email = getEmailForUser("dev1");
        String dev2Email = getEmailForUser("dev2");
        addOrgMember(ownerToken, orgId, dev1Email, OrgRole.DEVELOPER);
        addOrgMember(ownerToken, orgId, dev2Email, OrgRole.DEVELOPER);

        UUID dev1UserId = getMemberUserId(ownerToken, orgId, dev1Email);
        UUID dev2UserId = getMemberUserId(ownerToken, orgId, dev2Email);

        setProjectMember(ownerToken, projectId, dev1UserId, ProjectRole.CONTRIBUTOR);
        setProjectMember(ownerToken, projectId, dev2UserId, ProjectRole.VIEWER);

        mockMvc.perform(get("/projects/{projectId}/members", projectId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("PMEM-04: Remove project member succeeds")
        // ⚠️ REVIEW LATER: removes a CONTRIBUTOR — revisit once roles are finalised
    void shouldRemoveProjectMember() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("dev", "password");

        UUID orgId = createOrganization(ownerToken, "Org", null);
        UUID projectId = createProject(ownerToken, orgId, "Project", null, false);

        String devEmail = getEmailForUser("dev");
        addOrgMember(ownerToken, orgId, devEmail, OrgRole.DEVELOPER);
        UUID devUserId = getMemberUserId(ownerToken, orgId, devEmail);
        setProjectMember(ownerToken, projectId, devUserId, ProjectRole.CONTRIBUTOR);

        mockMvc.perform(delete("/projects/{projectId}/members/{userId}", projectId, devUserId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/projects/{projectId}/members", projectId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("PMEM-05: Remove project member that does not exist returns 404")
    void shouldReturn404WhenRemovingNonExistentProjectMember() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org", null);
        UUID projectId = createProject(ownerToken, orgId, "Project", null, false);

        mockMvc.perform(delete("/projects/{projectId}/members/{userId}", projectId, UUID.randomUUID())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PMEM-06: Set project member with missing role returns 400")
    void shouldRejectSetProjectMemberWithMissingRole() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org", null);
        UUID projectId = createProject(ownerToken, orgId, "Project", null, false);

        mockMvc.perform(put("/projects/{projectId}/members/{userId}", projectId, UUID.randomUUID())
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    // ─────────────────────────────────────────────
    // REPO TESTS
    // ─────────────────────────────────────────────

    @Test
    @DisplayName("REPO-01: Link new repo to project and verify response fields")
    void shouldLinkNewRepoToProject() throws Exception {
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
                .andExpect(jsonPath("$.repositoryId").exists())
                .andExpect(jsonPath("$.name").exists())
                .andExpect(jsonPath("$.provider").value("GITHUB"))
                .andExpect(jsonPath("$.webhookUrl").exists())
                .andExpect(jsonPath("$.webhookSecret").exists())
                .andExpect(jsonPath("$.status").exists())
                .andExpect(jsonPath("$.createdAt").exists());
    }

    @Test
    @DisplayName("REPO-02: Link existing repo (same provider + fullName) to second project reuses repo entity")
    void shouldReuseSameRepoWhenLinkedToSecondProject() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectOneId = createProject(token, orgId, "Project One", null, false);
        UUID projectTwoId = createProject(token, orgId, "Project Two", null, false);

        UUID repoId = linkRepo(token, projectOneId, RepoProvider.GITHUB, "shared/repo", "main");

        MvcResult result = mockMvc.perform(post("/projects/{projectId}/repos", projectTwoId)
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

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        UUID secondLinkRepoId = UUID.fromString(json.get("repositoryId").asText());

        assert repoId.equals(secondLinkRepoId) : "Same repo entity should be reused";
    }

    @Test
    @DisplayName("REPO-03: Link same repo twice to same project returns 409")
    void shouldReturn409WhenLinkingSameRepoTwiceToSameProject() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);

        linkRepo(token, projectId, RepoProvider.GITHUB, "octo/repo", "main");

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
    @DisplayName("REPO-04: Link repo to project in different organization returns 403")
    void shouldRejectLinkingRepoToDifferentOrganization() throws Exception {
        String token = registerAndLogin("owner", "password");

        UUID orgOneId = createOrganization(token, "Org One", null);
        UUID projectOneId = createProject(token, orgOneId, "Project One", null, false);
        linkRepo(token, projectOneId, RepoProvider.GITHUB, "shared/repo", "main");

        UUID orgTwoId = createOrganization(token, "Org Two", null);
        UUID projectTwoId = createProject(token, orgTwoId, "Project Two", null, false);

        mockMvc.perform(post("/projects/{projectId}/repos", projectTwoId)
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
    @DisplayName("REPO-05: Link repo with invalid repositoryUrl returns 400")
    void shouldRejectRepoWithInvalidFullName() throws Exception {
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
    @DisplayName("REPO-06: Link repo with missing provider returns 400")
    void shouldRejectRepoWithMissingProvider() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);

        mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"repositoryUrl\": \"https://github.com/owner/repo\", \"accessToken\": \"test-token\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("REPO-07: Link repo with missing fullName returns 400")
    void shouldRejectRepoWithMissingFullName() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);

        mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\": \"GITHUB\", \"accessToken\": \"test-token\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("REPO-08: List repos linked to project")
    void shouldListReposLinkedToProject() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);

        linkRepo(token, projectId, RepoProvider.GITHUB, "owner/repo-one", "main");
        linkRepo(token, projectId, RepoProvider.GITLAB, "owner/repo-two", "main");

        mockMvc.perform(get("/projects/{projectId}/repos", projectId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("REPO-09: List repos returns empty when no repos linked")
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
    @DisplayName("REPO-10: Get repo by ID returns correct fields")
    void shouldGetRepoById() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);
        UUID repoId = linkRepo(token, projectId, RepoProvider.GITHUB, "owner/repo", "main");

        mockMvc.perform(get("/repos/{repoId}", repoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(repoId.toString()))
                .andExpect(jsonPath("$.provider").value("GITHUB"))
                .andExpect(jsonPath("$.fullName").value("owner/repo"))
                .andExpect(jsonPath("$.defaultBranch").value("main"))
                .andExpect(jsonPath("$.projectCount").value(1));
    }

    @Test
    @DisplayName("REPO-11: Get repo that does not exist returns 404")
    void shouldReturn404ForNonExistentRepo() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(get("/repos/{repoId}", UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("REPO-12: Update repo default branch")
    void shouldUpdateRepoDefaultBranch() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);
        UUID repoId = linkRepo(token, projectId, RepoProvider.GITHUB, "owner/repo", "main");

        mockMvc.perform(patch("/repos/{repoId}", repoId)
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
    @DisplayName("REPO-13: Unlink repo from project removes only the link, not the repo")
    void shouldUnlinkRepoFromProjectWithoutDeletingRepo() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectOneId = createProject(token, orgId, "Project One", null, false);
        UUID projectTwoId = createProject(token, orgId, "Project Two", null, false);

        UUID repoId = linkRepo(token, projectOneId, RepoProvider.GITHUB, "owner/repo", "main");
        linkRepo(token, projectTwoId, RepoProvider.GITHUB, "owner/repo", "main");

        mockMvc.perform(delete("/projects/{projectId}/repos/{repoId}", projectOneId, repoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        // repo still exists because it is still linked to projectTwo
        mockMvc.perform(get("/repos/{repoId}", repoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // but it is no longer in project one's list
        mockMvc.perform(get("/projects/{projectId}/repos", projectOneId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("REPO-14: Unlink repo that is not linked to project returns 404")
    void shouldReturn404WhenUnlinkingRepoNotLinkedToProject() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectId = createProject(token, orgId, "Project", null, false);

        mockMvc.perform(delete("/projects/{projectId}/repos/{repoId}", projectId, UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("REPO-15: Hard delete repo removes repo and all its project links")
    void shouldHardDeleteRepoAndAllItsLinks() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectOneId = createProject(token, orgId, "Project One", null, false);
        UUID projectTwoId = createProject(token, orgId, "Project Two", null, false);

        UUID repoId = linkRepo(token, projectOneId, RepoProvider.GITHUB, "owner/repo", "main");
        linkRepo(token, projectTwoId, RepoProvider.GITHUB, "owner/repo", "main");

        mockMvc.perform(delete("/repos/{repoId}", repoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/repos/{repoId}", repoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        // both project repo lists should now be empty
        mockMvc.perform(get("/projects/{projectId}/repos", projectOneId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/projects/{projectId}/repos", projectTwoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("REPO-16: Delete repo that does not exist returns 404")
    void shouldReturn404WhenDeletingNonExistentRepo() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(delete("/repos/{repoId}", UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("REPO-17: Repo linked to multiple projects reflects correct projectCount")
    void shouldReflectCorrectProjectCountOnRepo() throws Exception {
        String token = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(token, "Org", null);
        UUID projectOneId = createProject(token, orgId, "Project One", null, false);
        UUID projectTwoId = createProject(token, orgId, "Project Two", null, false);

        UUID repoId = linkRepo(token, projectOneId, RepoProvider.GITHUB, "owner/repo", "main");
        linkRepo(token, projectTwoId, RepoProvider.GITHUB, "owner/repo", "main");

        mockMvc.perform(get("/repos/{repoId}", repoId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectCount").value(2));
    }

    // ─────────────────────────────────────────────
    // SECURITY TESTS
    // ─────────────────────────────────────────────

    @Test
    @DisplayName("SEC-01: Unauthenticated request to any endpoint returns 403")
    void shouldRejectUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get("/organizations")).andExpect(status().isForbidden());
        mockMvc.perform(post("/organizations")).andExpect(status().isForbidden());
        mockMvc.perform(get("/projects/{id}", UUID.randomUUID())).andExpect(status().isForbidden());
        mockMvc.perform(get("/repos/{id}", UUID.randomUUID())).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("SEC-02: User cannot access org they do not belong to")
        // ⚠️ REVIEW LATER: org membership access rules may change once roles are finalised
    void shouldRejectAccessToOrgUserDoesNotBelongTo() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String outsiderToken = registerAndLogin("outsider", "password");

        UUID orgId = createOrganization(ownerToken, "Private Org", null);

        mockMvc.perform(get("/organizations/{id}", orgId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("SEC-03: Non-member cannot list projects in org")
        // ⚠️ REVIEW LATER: project listing access rules may change once roles are finalised
    void shouldRejectNonMemberListingProjects() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String outsiderToken = registerAndLogin("outsider", "password");

        UUID orgId = createOrganization(ownerToken, "Org", null);

        mockMvc.perform(get("/organizations/{orgId}/projects", orgId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("SEC-04: Public project is not accessible by unauthenticated user")
    void shouldAllowPublicProjectAccess() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org", null);
        UUID projectId = createProject(ownerToken, orgId, "Public Project", null, true);

        mockMvc.perform(get("/projects/{projectId}", projectId))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("SEC-05: Private project is not accessible by non-member")
        // ⚠️ REVIEW LATER: project visibility rules may change once roles are finalised
    void shouldRejectNonMemberAccessToPrivateProject() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String outsiderToken = registerAndLogin("outsider", "password");

        UUID orgId = createOrganization(ownerToken, "Org", null);
        UUID projectId = createProject(ownerToken, orgId, "Private Project", null, false);

        mockMvc.perform(get("/projects/{projectId}", projectId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("MEM-11: ORG_ADMIN can add members to organization")
        // ⚠️ REVIEW LATER: asserts ORG_ADMIN is permitted — revisit once roles are finalised
    void shouldAllowOrgAdminToAddMember() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String adminToken = registerAndLogin("admin", "password");
        registerAndLogin("target", "password");

        String adminEmail = getEmailForUser("admin");
        String targetEmail = getEmailForUser("target");

        UUID orgId = createOrganization(ownerToken, "Org", null);
        addOrgMember(ownerToken, orgId, adminEmail, OrgRole.ORG_ADMIN);

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrganizationMemberRequest.builder()
                                        .email(targetEmail)
                                        .role(OrgRole.DEVELOPER)
                                        .build())))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("MEM-12: Cannot add a member with ORG_OWNER role — org can only have one owner")
    // ⚠️ REVIEW LATER: single-owner constraint may change once roles are finalised
    void shouldRejectAddingMemberWithOwnerRole() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("target", "password");
        String targetEmail = getEmailForUser("target");
        UUID orgId = createOrganization(ownerToken, "Org", null);

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrganizationMemberRequest.builder()
                                        .email(targetEmail)
                                        .role(OrgRole.ORG_OWNER)
                                        .build())))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("MEM-13: Cannot promote a member to ORG_OWNER via role update")
    // ⚠️ REVIEW LATER: single-owner constraint may change once roles are finalised
    void shouldRejectPromotingMemberToOwner() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        registerAndLogin("dev", "password");
        String devEmail = getEmailForUser("dev");
        UUID orgId = createOrganization(ownerToken, "Org", null);
        addOrgMember(ownerToken, orgId, devEmail, OrgRole.DEVELOPER);
        UUID devUserId = getMemberUserId(ownerToken, orgId, devEmail);

        mockMvc.perform(put("/organizations/{orgId}/members/{userId}", orgId, devUserId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateOrganizationMemberRoleRequest.builder()
                                        .role(OrgRole.ORG_OWNER)
                                        .build())))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("MEM-15: Cannot remove the last organization owner")
        // ⚠️ REVIEW LATER: owner-removal protection may change once roles are finalised
    void shouldRejectRemovalOfLastOrganizationOwner() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org", null);
        UUID ownerUserId = getMemberUserId(ownerToken, orgId, getEmailForUser("owner"));

        mockMvc.perform(delete("/organizations/{orgId}/members/{userId}", orgId, ownerUserId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("MEM-16: Owner cannot downgrade their own role")
        // ⚠️ REVIEW LATER: role self-demotion rules may change once roles are finalised
    void shouldRejectOwnerDowngradingOwnRole() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        UUID orgId = createOrganization(ownerToken, "Org", null);
        UUID ownerUserId = getMemberUserId(ownerToken, orgId, getEmailForUser("owner"));

        mockMvc.perform(put("/organizations/{orgId}/members/{userId}", orgId, ownerUserId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                UpdateOrganizationMemberRoleRequest.builder()
                                        .role(OrgRole.DEVELOPER)
                                        .build())))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PROJ-19: Link repo to non-existent project returns 404")
    void shouldReturn404WhenLinkingRepoToNonExistentProject() throws Exception {
        String token = registerAndLogin("owner", "password");

        mockMvc.perform(post("/projects/{projectId}/repos", UUID.randomUUID())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                ConnectRepoRequest.builder()
                                        .provider(RepoProvider.GITHUB)
                                        .repositoryUrl(repoUrl(RepoProvider.GITHUB, "owner/repo"))
                                        .accessToken(TEST_ACCESS_TOKEN)
                                        .defaultBranch("main")
                                        .build())))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PROJ-20: DEVELOPER cannot delete a project")
        // ⚠️ REVIEW LATER: asserts DEVELOPER is forbidden from delete — revisit once roles are finalised
    void shouldRejectDeveloperDeletingProject() throws Exception {
        String ownerToken = registerAndLogin("owner", "password");
        String devToken = registerAndLogin("dev", "password");

        String devEmail = getEmailForUser("dev");
        UUID orgId = createOrganization(ownerToken, "Org", null);
        UUID projectId = createProject(ownerToken, orgId, "Secure Project", null, false);
        addOrgMember(ownerToken, orgId, devEmail, OrgRole.DEVELOPER);

        mockMvc.perform(post("/projects/{projectId}/delete", projectId)
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                DeleteProjectRequest.builder()
                                        .confirmProjectName("Secure Project")
                                        .build())))
                .andExpect(status().isForbidden());
    }

    // ─────────────────────────────────────────────
    // HELPERS
    // ─────────────────────────────────────────────

    private String registerAndLogin(String username, String password) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(username, password))))
                .andExpect(status().isOk());

        updateUserEmail(username, username + "@test.local");

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest(username, password))))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken").asText();
    }

    private void updateUserEmail(String username, String email) {
        User user = userRepository.findByUsername(username).orElseThrow();
        user.setEmail(email);
        userRepository.save(user);
    }

    private String getEmailForUser(String username) {
        return username + "@test.local";
    }

    private UUID createOrganization(String token, String name, String description) throws Exception {
        MvcResult result = mockMvc.perform(post("/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateOrganizationRequest.builder()
                                        .name(name)
                                        .description(description)
                                        .build())))
                .andExpect(status().isCreated())
                .andReturn();

        return UUID.fromString(objectMapper.readTree(
                result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createProject(String token, UUID organizationId, String name,
                               String description, boolean isPublic) throws Exception {
        MvcResult result = mockMvc.perform(post("/organizations/{orgId}/projects", organizationId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                CreateProjectRequest.builder()
                                        .name(name)
                                        .description(description)
                                        .isPublic(isPublic)
                                        .build())))
                .andExpect(status().isCreated())
                .andReturn();

        return UUID.fromString(objectMapper.readTree(
                result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID linkRepo(String token, UUID projectId, RepoProvider provider,
                          String fullName, String defaultBranch) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects/{projectId}/repos", projectId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                ConnectRepoRequest.builder()
                                        .provider(provider)
                                        .repositoryUrl(repoUrl(provider, fullName))
                                        .accessToken(TEST_ACCESS_TOKEN)
                                        .defaultBranch(defaultBranch)
                                        .build())))
                .andExpect(status().isCreated())
                .andReturn();

        return UUID.fromString(objectMapper.readTree(
                result.getResponse().getContentAsString()).get("repositoryId").asText());
    }

    private String repoUrl(RepoProvider provider, String fullName) {
        String baseUrl = provider == RepoProvider.GITLAB ? "https://gitlab.com/" : "https://github.com/";
        return baseUrl + fullName;
    }

    private UUID addOrgMember(String token, UUID orgId, String email, OrgRole role) throws Exception {
        MvcResult result = mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                AddOrganizationMemberRequest.builder()
                                        .email(email)
                                        .role(role)
                                        .build())))
                .andExpect(status().isCreated())
                .andReturn();

        return UUID.fromString(objectMapper.readTree(
                result.getResponse().getContentAsString()).get("memberId").asText());
    }

    private UUID getMemberUserId(String token, UUID orgId, String email) throws Exception {
        MvcResult result = mockMvc.perform(get("/organizations/{orgId}/members", orgId)
                        .header("Authorization", "Bearer " + token))
                .andReturn();

        JsonNode members = objectMapper.readTree(result.getResponse().getContentAsString());
        for (JsonNode member : members) {
            if (member.get("email").asText().equals(email)) {
                return UUID.fromString(member.get("userId").asText());
            }
        }
        throw new IllegalStateException("Member with email " + email + " not found in org " + orgId);
    }

    private void setProjectMember(String token, UUID projectId, UUID userId,
                                  ProjectRole role) throws Exception {
        mockMvc.perform(put("/projects/{projectId}/members/{userId}", projectId, userId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                SetProjectMemberRequest.builder()
                                        .projectRole(role)
                                        .build())))
                .andExpect(status().isOk());
    }
}