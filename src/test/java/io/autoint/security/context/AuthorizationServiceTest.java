package io.autoint.security.context;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import io.autoint.enums.ProjectRole;
import io.autoint.enums.UserRoleName;
import io.autoint.exception.ForbiddenActionException;
import io.autoint.exception.InsufficientProjectRoleException;
import io.autoint.model.entity.PullRequest;
import io.autoint.model.entity.Repo;
import io.autoint.model.entity.User;
import io.autoint.repository.ProjectMemberRepository;
import io.autoint.repository.ProjectRepository;
import io.autoint.repository.PullRequestRepository;
import io.autoint.repository.RepoRepository;
import io.autoint.repository.UserRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuthorizationServiceTest {

    @Mock
    private ProjectMemberRepository projectMemberRepo;

    @Mock
    private ProjectRepository projectRepo;

    @Mock
    private RepoRepository repoRepo;

    @Mock
    private PullRequestRepository pullRequestRepo;

    @Mock
    private UserRepository userRepo;

    private AuthorizationService authorizationService;

    private UUID userId;
    private UUID orgId;
    private UUID projectId;
    private UUID repoId;
    private UUID prId;

    @BeforeEach
    void setUp() {
        authorizationService = new AuthorizationService(projectMemberRepo,
            projectRepo, repoRepo, pullRequestRepo, userRepo);
        userId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        repoId = UUID.randomUUID();
        prId = UUID.randomUUID();
    }

    // ── System Admin Tests ───────────────────────────────────────────

    @Test
    void isSystemAdmin_withAdminRole_returnsTrue() {
        Set<UserRoleName> roles = new HashSet<>();
        roles.add(UserRoleName.ADMIN);
        User user = User.builder().id(userId).roles(roles).build();

        when(userRepo.findById(userId)).thenReturn(Optional.of(user));

        assert authorizationService.isSystemAdmin(userId);
    }

    @Test
    void isSystemAdmin_withoutAdminRole_returnsFalse() {
        User user = User.builder().id(userId).roles(new HashSet<>()).build();

        when(userRepo.findById(userId)).thenReturn(Optional.of(user));

        assert !authorizationService.isSystemAdmin(userId);
    }

    @Test
    void isSystemAdmin_userNotFound_returnsFalse() {
        when(userRepo.findById(userId)).thenReturn(Optional.empty());

        assert !authorizationService.isSystemAdmin(userId);
    }

    // ── Org Membership Tests ─────────────────────────────────────────

    @Test
    void requireOrgMembership_memberExists_succeeds() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.existsByOrgIdAndUserId(orgId, userId)).thenReturn(true);

        assertDoesNotThrow(() -> authorizationService.requireOrgMembership(orgId, userId));
    }

    @Test
    void requireOrgMembership_memberNotExists_throws() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.existsByOrgIdAndUserId(orgId, userId)).thenReturn(false);

        assertThrows(ForbiddenActionException.class,
            () -> authorizationService.requireOrgMembership(orgId, userId));
    }

    @Test
    void requireOrgMembership_systemAdmin_bypasses() {
        Set<UserRoleName> roles = new HashSet<>();
        roles.add(UserRoleName.ADMIN);
        User user = User.builder().id(userId).roles(roles).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(user));

        assertDoesNotThrow(() -> authorizationService.requireOrgMembership(orgId, userId));
    }

    // ── Org Role Tests (now backed by project roles in org) ──────────

    @Test
    void requireOrgRole_contributorCannotDoAdmin_throws() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.findRolesByOrgIdAndUserId(orgId, userId)).thenReturn(List.of(ProjectRole.CONTRIBUTOR));

        assertThrows(InsufficientProjectRoleException.class,
            () -> authorizationService.requireOrgRole(orgId, userId, ProjectRole.PROJECT_ADMIN));
    }

    @Test
    void requireOrgRole_adminCanDoAdmin_succeeds() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.findRolesByOrgIdAndUserId(orgId, userId)).thenReturn(List.of(ProjectRole.PROJECT_ADMIN));

        assertDoesNotThrow(() -> authorizationService.requireOrgRole(orgId, userId, ProjectRole.PROJECT_ADMIN));
    }

    @Test
    void requireOrgRole_ownerCanDoAdmin_succeeds() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.findRolesByOrgIdAndUserId(orgId, userId)).thenReturn(List.of(ProjectRole.PROJECT_OWNER));

        assertDoesNotThrow(() -> authorizationService.requireOrgRole(orgId, userId, ProjectRole.PROJECT_ADMIN));
    }

    @Test
    void requireOrgRole_viewerCannotDoContributor_throws() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.findRolesByOrgIdAndUserId(orgId, userId)).thenReturn(List.of(ProjectRole.VIEWER));

        assertThrows(InsufficientProjectRoleException.class,
            () -> authorizationService.requireOrgRole(orgId, userId, ProjectRole.CONTRIBUTOR));
    }

    @Test
    void requireOrgRole_multipleRolesAccepted_contributorMatches() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.findRolesByOrgIdAndUserId(orgId, userId)).thenReturn(List.of(ProjectRole.CONTRIBUTOR));

        assertDoesNotThrow(() -> authorizationService.requireOrgRole(orgId, userId, ProjectRole.PROJECT_ADMIN, ProjectRole.CONTRIBUTOR));
    }

    @Test
    void requireOrgRole_notMemberOfOrg_throws() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.findRolesByOrgIdAndUserId(orgId, userId)).thenReturn(List.of());

        assertThrows(ForbiddenActionException.class,
            () -> authorizationService.requireOrgRole(orgId, userId, ProjectRole.CONTRIBUTOR));
    }

    // ── Project Membership Tests ─────────────────────────────────────

    @Test
    void requireProjectMembership_memberExists_succeeds() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.existsByProjectIdAndUserId(projectId, userId)).thenReturn(true);

        assertDoesNotThrow(() -> authorizationService.requireProjectMembership(projectId, userId));
    }

    @Test
    void requireProjectMembership_memberNotExists_throws() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.existsByProjectIdAndUserId(projectId, userId)).thenReturn(false);

        assertThrows(ForbiddenActionException.class,
            () -> authorizationService.requireProjectMembership(projectId, userId));
    }

    // ── Project Role Tests ───────────────────────────────────────────

    @Test
    void requireProjectRole_contributorCannotDoAdmin_throws() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.findRoleByProjectIdAndUserId(projectId, userId)).thenReturn(Optional.of(ProjectRole.CONTRIBUTOR));

        assertThrows(InsufficientProjectRoleException.class,
            () -> authorizationService.requireProjectRole(projectId, userId, ProjectRole.PROJECT_ADMIN));
    }

    @Test
    void requireProjectRole_adminCanDoAdmin_succeeds() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.findRoleByProjectIdAndUserId(projectId, userId)).thenReturn(Optional.of(ProjectRole.PROJECT_ADMIN));

        assertDoesNotThrow(() -> authorizationService.requireProjectRole(projectId, userId, ProjectRole.PROJECT_ADMIN));
    }

    @Test
    void requireProjectRole_ownerCanDoAdmin_succeeds() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.findRoleByProjectIdAndUserId(projectId, userId)).thenReturn(Optional.of(ProjectRole.PROJECT_OWNER));

        assertDoesNotThrow(() -> authorizationService.requireProjectRole(projectId, userId, ProjectRole.PROJECT_ADMIN));
    }

    @Test
    void requireProjectOwner_ownerSucceeds() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.findRoleByProjectIdAndUserId(projectId, userId)).thenReturn(Optional.of(ProjectRole.PROJECT_OWNER));

        assertDoesNotThrow(() -> authorizationService.requireProjectOwner(projectId, userId));
    }

    @Test
    void requireProjectOwner_adminFails() {
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(projectMemberRepo.findRoleByProjectIdAndUserId(projectId, userId)).thenReturn(Optional.of(ProjectRole.PROJECT_ADMIN));

        assertThrows(InsufficientProjectRoleException.class,
            () -> authorizationService.requireProjectOwner(projectId, userId));
    }

    // ── Repo Access Tests ────────────────────────────────────────────

    @Test
    void requireRepoAccess_memberOfOrg_succeeds() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(repoRepo.findById(repoId)).thenReturn(Optional.of(repo));
        when(projectMemberRepo.existsByOrgIdAndUserId(orgId, userId)).thenReturn(true);

        assertDoesNotThrow(() -> authorizationService.requireRepoAccess(repoId, userId));
    }

    @Test
    void requireRepoAccess_notMemberOfOrg_throws() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(repoRepo.findById(repoId)).thenReturn(Optional.of(repo));
        when(projectMemberRepo.existsByOrgIdAndUserId(orgId, userId)).thenReturn(false);

        assertThrows(ForbiddenActionException.class,
            () -> authorizationService.requireRepoAccess(repoId, userId));
    }

    @Test
    void requireRepoWriteAccess_projectAdmin_succeeds() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(repoRepo.findById(repoId)).thenReturn(Optional.of(repo));
        when(projectMemberRepo.findRolesByOrgIdAndUserId(orgId, userId)).thenReturn(List.of(ProjectRole.PROJECT_ADMIN));

        assertDoesNotThrow(() -> authorizationService.requireRepoWriteAccess(repoId, userId));
    }

    @Test
    void requireRepoWriteAccess_contributor_fails() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(repoRepo.findById(repoId)).thenReturn(Optional.of(repo));
        when(projectMemberRepo.findRolesByOrgIdAndUserId(orgId, userId)).thenReturn(List.of(ProjectRole.CONTRIBUTOR));

        assertThrows(InsufficientProjectRoleException.class,
            () -> authorizationService.requireRepoWriteAccess(repoId, userId));
    }

    // ── PR Access Tests ──────────────────────────────────────────────

    @Test
    void requirePRAccess_memberOfOrgWithRepo_succeeds() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        PullRequest pr = PullRequest.builder().id(prId).repo(repo).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(pullRequestRepo.findById(prId)).thenReturn(Optional.of(pr));
        when(projectMemberRepo.existsByOrgIdAndUserId(orgId, userId)).thenReturn(true);

        assertDoesNotThrow(() -> authorizationService.requirePRAccess(prId, userId));
    }

    @Test
    void requirePRAccess_notMemberOfOrg_throws() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        PullRequest pr = PullRequest.builder().id(prId).repo(repo).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(pullRequestRepo.findById(prId)).thenReturn(Optional.of(pr));
        when(projectMemberRepo.existsByOrgIdAndUserId(orgId, userId)).thenReturn(false);

        assertThrows(ForbiddenActionException.class,
            () -> authorizationService.requirePRAccess(prId, userId));
    }

    @Test
    void requirePRWriteAccess_contributor_succeeds() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        PullRequest pr = PullRequest.builder().id(prId).repo(repo).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(pullRequestRepo.findById(prId)).thenReturn(Optional.of(pr));
        when(projectMemberRepo.findRolesByOrgIdAndUserId(orgId, userId)).thenReturn(List.of(ProjectRole.CONTRIBUTOR));

        assertDoesNotThrow(() -> authorizationService.requirePRWriteAccess(prId, userId));
    }

    @Test
    void requirePRWriteAccess_viewer_fails() {
        Repo repo = Repo.builder().id(repoId).organizationId(orgId).build();
        PullRequest pr = PullRequest.builder().id(prId).repo(repo).build();
        when(userRepo.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).roles(new HashSet<>()).build()));
        when(pullRequestRepo.findById(prId)).thenReturn(Optional.of(pr));
        when(projectMemberRepo.findRolesByOrgIdAndUserId(orgId, userId)).thenReturn(List.of(ProjectRole.VIEWER));

        assertThrows(InsufficientProjectRoleException.class,
            () -> authorizationService.requirePRWriteAccess(prId, userId));
    }
}
