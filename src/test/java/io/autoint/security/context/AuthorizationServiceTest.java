package io.autoint.security.context;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import io.autoint.enums.OrganizationMemberRole;
import io.autoint.enums.ProjectRole;
import io.autoint.enums.UserRoleName;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.model.entity.OrganizationMember;
import io.autoint.model.entity.ProjectMember;
import io.autoint.model.entity.PullRequest;
import io.autoint.model.entity.Repo;
import io.autoint.model.entity.User;
import io.autoint.repository.OrganizationMemberRepository;
import io.autoint.repository.ProjectMemberRepository;
import io.autoint.repository.PullRequestRepository;
import io.autoint.repository.RepoRepository;
import io.autoint.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class AuthorizationServiceTest {

    @Mock
    private ProjectMemberRepository projectMemberRepo;

    @Mock
    private OrganizationMemberRepository organizationMemberRepo;

    @Mock
    private RepoRepository repoRepo;

    @Mock
    private PullRequestRepository pullRequestRepo;

    @Mock
    private UserRepository userRepo;

    @InjectMocks
    private AuthorizationService authorizationService;

    private UUID userId;
    private UUID orgId;
    private UUID projectId;
    private UUID repoId;
    private UUID prId;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        repoId = UUID.randomUUID();
        prId = UUID.randomUUID();
    }

    // ── Helpers ──────────────────────────────────────────────────────────

    private User regularUser() {
        return User.builder().id(userId).roles(new HashSet<>()).build();
    }

    private User adminUser() {
        Set<UserRoleName> roles = new HashSet<>();
        roles.add(UserRoleName.ADMIN);
        return User.builder().id(userId).roles(roles).build();
    }

    private OrganizationMember orgMemberWith(OrganizationMemberRole role) {
        return OrganizationMember.builder()
                .userId(userId)
                .role(role)
                .build();
    }

    private ProjectMember projectMemberWith(ProjectRole role) {
        return ProjectMember.builder()
                .userId(userId)
                .projectRole(role)
                .build();
    }

    // ── isSystemAdmin ────────────────────────────────────────────────────

    @Test
    @DisplayName("isSystemAdmin: user with ADMIN role returns true")
    void isSystemAdmin_withAdminRole_returnsTrue() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(adminUser()));
        assert authorizationService.isSystemAdmin(userId);
    }

    @Test
    @DisplayName("isSystemAdmin: user without ADMIN role returns false")
    void isSystemAdmin_withoutAdminRole_returnsFalse() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        assert !authorizationService.isSystemAdmin(userId);
    }

    @Test
    @DisplayName("isSystemAdmin: user not found returns false")
    void isSystemAdmin_userNotFound_returnsFalse() {
        when(userRepo.findById(userId)).thenReturn(Optional.empty());
        assert !authorizationService.isSystemAdmin(userId);
    }

    // ── requireSelf ──────────────────────────────────────────────────────

    @Test
    @DisplayName("requireSelf: caller matches target — succeeds")
    void requireSelf_sameUser_succeeds() {
        assertDoesNotThrow(() -> authorizationService.requireSelf(userId, userId));
    }

    @Test
    @DisplayName("requireSelf: caller does not match target — throws")
    void requireSelf_differentUser_throws() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        assertThrows(ForbiddenActionException.class,
                () -> authorizationService.requireSelf(UUID.randomUUID(), userId));
    }

    @Test
    @DisplayName("requireSelf: system admin bypasses self-check")
    void requireSelf_systemAdmin_bypasses() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(adminUser()));
        assertDoesNotThrow(() -> authorizationService.requireSelf(UUID.randomUUID(), userId));
    }

    // ── requireRole (Org) ────────────────────────────────────────────────

    @Test
    @DisplayName("requireRole(org): caller holds required role — succeeds")
    void requireOrgRole_holdsRequiredRole_succeeds() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(organizationMemberRepo.findByOrganizationIdAndUserId(orgId, userId))
                .thenReturn(Optional.of(orgMemberWith(OrganizationMemberRole.ADMIN)));

        assertDoesNotThrow(() -> authorizationService.requireRole(userId, orgId, OrganizationMemberRole.ADMIN));
    }

    @Test
    @DisplayName("requireRole(org): caller holds OWNER, ADMIN required — succeeds")
    void requireOrgRole_ownerMeetsAdminRequirement_succeeds() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(organizationMemberRepo.findByOrganizationIdAndUserId(orgId, userId))
                .thenReturn(Optional.of(orgMemberWith(OrganizationMemberRole.OWNER)));

        assertDoesNotThrow(() -> authorizationService.requireRole(userId, orgId,
                OrganizationMemberRole.OWNER, OrganizationMemberRole.ADMIN));
    }

    @Test
    @DisplayName("requireRole(org): MEMBER cannot satisfy ADMIN requirement — throws")
    void requireOrgRole_memberCannotDoAdmin_throws() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(organizationMemberRepo.findByOrganizationIdAndUserId(orgId, userId))
                .thenReturn(Optional.of(orgMemberWith(OrganizationMemberRole.MEMBER)));

        assertThrows(ForbiddenActionException.class,
                () -> authorizationService.requireRole(userId, orgId, OrganizationMemberRole.ADMIN));
    }

    @Test
    @DisplayName("requireRole(org): not a member — throws")
    void requireOrgRole_notMember_throws() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(organizationMemberRepo.findByOrganizationIdAndUserId(orgId, userId))
                .thenReturn(Optional.empty());

        assertThrows(ForbiddenActionException.class,
                () -> authorizationService.requireRole(userId, orgId, OrganizationMemberRole.MEMBER));
    }

    @Test
    @DisplayName("requireRole(org): system admin bypasses org role check")
    void requireOrgRole_systemAdmin_bypasses() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(adminUser()));

        assertDoesNotThrow(() -> authorizationService.requireRole(userId, orgId, OrganizationMemberRole.OWNER));
    }

    // ── requireRole (Project) ────────────────────────────────────────────

    @Test
    @DisplayName("requireRole(project): caller holds required project role — succeeds")
    void requireProjectRole_holdsRequiredRole_succeeds() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(projectMemberRepo.findByProjectIdAndUserId(projectId, userId))
                .thenReturn(Optional.of(projectMemberWith(ProjectRole.ADMIN)));

        assertDoesNotThrow(() -> authorizationService.requireRole(userId, projectId, ProjectRole.ADMIN));
    }

    @Test
    @DisplayName("requireRole(project): OWNER satisfies ADMIN requirement — succeeds")
    void requireProjectRole_ownerMeetsAdminRequirement_succeeds() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(projectMemberRepo.findByProjectIdAndUserId(projectId, userId))
                .thenReturn(Optional.of(projectMemberWith(ProjectRole.OWNER)));

        assertDoesNotThrow(() -> authorizationService.requireRole(userId, projectId,
                ProjectRole.ADMIN, ProjectRole.OWNER));
    }

    @Test
    @DisplayName("requireRole(project): CONTRIBUTOR cannot satisfy ADMIN — throws")
    void requireProjectRole_contributorCannotDoAdmin_throws() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(projectMemberRepo.findByProjectIdAndUserId(projectId, userId))
                .thenReturn(Optional.of(projectMemberWith(ProjectRole.CONTRIBUTOR)));

        assertThrows(ForbiddenActionException.class,
                () -> authorizationService.requireRole(userId, projectId, ProjectRole.ADMIN));
    }

    @Test
    @DisplayName("requireRole(project): not a project member — throws")
    void requireProjectRole_notMember_throws() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(projectMemberRepo.findByProjectIdAndUserId(projectId, userId))
                .thenReturn(Optional.empty());

        assertThrows(ForbiddenActionException.class,
                () -> authorizationService.requireRole(userId, projectId, ProjectRole.VIEWER));
    }

    @Test
    @DisplayName("requireRole(project): VIEWER satisfies one of multiple accepted roles — succeeds")
    void requireProjectRole_viewerMatchesOneOfMultiple_succeeds() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(projectMemberRepo.findByProjectIdAndUserId(projectId, userId))
                .thenReturn(Optional.of(projectMemberWith(ProjectRole.VIEWER)));

        assertDoesNotThrow(() -> authorizationService.requireRole(userId, projectId,
                ProjectRole.ADMIN, ProjectRole.CONTRIBUTOR, ProjectRole.VIEWER));
    }

    @Test
    @DisplayName("requireRole(project): system admin bypasses project role check")
    void requireProjectRole_systemAdmin_bypasses() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(adminUser()));

        assertDoesNotThrow(() -> authorizationService.requireRole(userId, projectId, ProjectRole.OWNER));
    }

    // ── requireRepoAccess ────────────────────────────────────────────────
    // The service reads repo.getOrganizationId() and passes it to requireRole(userId, <id>, ProjectRole...)
    // which resolves via projectMemberRepo using that id as the projectId key.

    @Test
    @DisplayName("requireRepoAccess: project VIEWER can read repo — succeeds")
    void requireRepoAccess_projectMember_succeeds() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(repoRepo.findById(repoId)).thenReturn(Optional.of(repo));
        when(projectMemberRepo.findByProjectIdAndUserId(orgId, userId))
                .thenReturn(Optional.of(projectMemberWith(ProjectRole.VIEWER)));

        assertDoesNotThrow(() -> authorizationService.requireRepoAccess(repoId, userId));
    }

    @Test
    @DisplayName("requireRepoAccess: non-member cannot read repo — throws")
    void requireRepoAccess_nonMember_throws() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(repoRepo.findById(repoId)).thenReturn(Optional.of(repo));
        when(projectMemberRepo.findByProjectIdAndUserId(orgId, userId))
                .thenReturn(Optional.empty());

        assertThrows(ForbiddenActionException.class,
                () -> authorizationService.requireRepoAccess(repoId, userId));
    }

    @Test
    @DisplayName("requireRepoAccess: system admin bypasses — succeeds")
    void requireRepoAccess_systemAdmin_bypasses() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(adminUser()));

        assertDoesNotThrow(() -> authorizationService.requireRepoAccess(repoId, userId));
    }

    // ── requireRepoWriteAccess ───────────────────────────────────────────
    // The service calls requireRole(userId, orgId, ProjectRole...) where orgId is
    // repo.getOrganizationId(). The ProjectRole overload resolves via projectMemberRepo.

    @Test
    @DisplayName("requireRepoWriteAccess: project ADMIN can write repo — succeeds")
    void requireRepoWriteAccess_projectAdmin_succeeds() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(repoRepo.findById(repoId)).thenReturn(Optional.of(repo));
        when(projectMemberRepo.findByProjectIdAndUserId(orgId, userId))
                .thenReturn(Optional.of(projectMemberWith(ProjectRole.ADMIN)));

        assertDoesNotThrow(() -> authorizationService.requireRepoWriteAccess(repoId, userId));
    }

    @Test
    @DisplayName("requireRepoWriteAccess: project OWNER can write repo — succeeds")
    void requireRepoWriteAccess_projectOwner_succeeds() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(repoRepo.findById(repoId)).thenReturn(Optional.of(repo));
        when(projectMemberRepo.findByProjectIdAndUserId(orgId, userId))
                .thenReturn(Optional.of(projectMemberWith(ProjectRole.OWNER)));

        assertDoesNotThrow(() -> authorizationService.requireRepoWriteAccess(repoId, userId));
    }

    @Test
    @DisplayName("requireRepoWriteAccess: VIEWER cannot write repo — throws")
    void requireRepoWriteAccess_viewer_throws() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(repoRepo.findById(repoId)).thenReturn(Optional.of(repo));
        when(projectMemberRepo.findByProjectIdAndUserId(orgId, userId))
                .thenReturn(Optional.of(projectMemberWith(ProjectRole.VIEWER)));

        assertThrows(ForbiddenActionException.class,
                () -> authorizationService.requireRepoWriteAccess(repoId, userId));
    }

    @Test
    @DisplayName("requireRepoWriteAccess: system admin bypasses — succeeds")
    void requireRepoWriteAccess_systemAdmin_bypasses() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(adminUser()));

        assertDoesNotThrow(() -> authorizationService.requireRepoWriteAccess(repoId, userId));
    }

    // ── requirePRAccess ──────────────────────────────────────────────────

    @Test
    @DisplayName("requirePRAccess: existing PR — does not throw (stub, no project check yet)")
    void requirePRAccess_prExists_doesNotThrow() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        PullRequest pr = PullRequest.builder().id(prId).repo(repo).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(pullRequestRepo.findById(prId)).thenReturn(Optional.of(pr));

        assertDoesNotThrow(() -> authorizationService.requirePRAccess(prId, userId));
    }

    @Test
    @DisplayName("requirePRAccess: PR not found — throws ForbiddenActionException")
    void requirePRAccess_prNotFound_throws() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(pullRequestRepo.findById(prId)).thenReturn(Optional.empty());

        assertThrows(ForbiddenActionException.class,
                () -> authorizationService.requirePRAccess(prId, userId));
    }

    @Test
    @DisplayName("requirePRAccess: system admin bypasses — succeeds")
    void requirePRAccess_systemAdmin_bypasses() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(adminUser()));

        assertDoesNotThrow(() -> authorizationService.requirePRAccess(prId, userId));
    }

    // ── requirePRWriteAccess ─────────────────────────────────────────────

    @Test
    @DisplayName("requirePRWriteAccess: existing PR — does not throw (stub, no project check yet)")
    void requirePRWriteAccess_prExists_doesNotThrow() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        PullRequest pr = PullRequest.builder().id(prId).repo(repo).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(pullRequestRepo.findById(prId)).thenReturn(Optional.of(pr));

        assertDoesNotThrow(() -> authorizationService.requirePRWriteAccess(prId, userId));
    }

    @Test
    @DisplayName("requirePRWriteAccess: PR not found — throws ForbiddenActionException")
    void requirePRWriteAccess_prNotFound_throws() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(regularUser()));
        when(pullRequestRepo.findById(prId)).thenReturn(Optional.empty());

        assertThrows(ForbiddenActionException.class,
                () -> authorizationService.requirePRWriteAccess(prId, userId));
    }

    @Test
    @DisplayName("requirePRWriteAccess: system admin bypasses — succeeds")
    void requirePRWriteAccess_systemAdmin_bypasses() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(adminUser()));

        assertDoesNotThrow(() -> authorizationService.requirePRWriteAccess(prId, userId));
    }
}
