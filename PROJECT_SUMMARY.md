# AutoInt — Project Summary

> Last updated: 2026-05-02  
> Status: **Active development — early stage**

---

## 1. Project Overview

**AutoInt** is a Spring Boot backend service (Java 21) that provides multi-tenant, organization-scoped automation infrastructure. It manages users, organizations, projects, source-code repositories, pull requests, and webhook integrations, with authentication, invitation flows, avatar storage, and asynchronous email notifications. The project is a foundation layer — PR analysis (LLM integration), webhook processing, pipeline hooks, and event listeners are explicitly stubbed as "REVIEW LATER" items.

**Base package:** `io.autoint`  
**Build tool:** Maven  
**Spring Boot version:** 3.5.13  
**Database (prod):** PostgreSQL | **Database (test):** H2 in-memory

---

## 2. Tech Stack

| Layer | Technology |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 3.5.13 |
| Persistence | Spring Data JPA + Hibernate, PostgreSQL |
| Security | Spring Security, JWT (jjwt 0.13.0) |
| Messaging | Spring AMQP (RabbitMQ) + Spring Kafka |
| Reactive | Spring WebFlux / Project Reactor |
| Mail | Spring Mail (JavaMailSender) |
| Async | `@Async` + `ThreadPoolTaskExecutor` |
| Validation | Jakarta Bean Validation |
| Utilities | Lombok, Spring Actuator, Spring DevTools |
| Testing | Spring Boot Test, H2, Reactor Test, spring-rabbit-test, spring-kafka-test |

---

## 3. Domain Model

### 3.1 Entity Relationship Overview

```
Organization 1──* OrganizationMember (userId, OrgRole, OrgMemberStatus)
Organization 1──* Project
Project      1──* ProjectMember (userId, ProjectRole, permissions[])
Project      1──* ProjectRepo (join table)
Repo         1──* ProjectRepo (join table)
Repo         1──* PullRequest
PullRequest  1──* BreakingChange
PullRequest  1──* PRComment
User         1──1 UserPreferences
User         ──  organizationId (FK to Organization, stored as UUID column — NOT a JPA relationship)
Invitation   ──  organizationId (UUID column)
Attachment   ──  ownerId + serviceOwner (generic, owner-agnostic)
```

### 3.2 Entities

#### `User` (`users` table)
| Field | Type | Notes |
|---|---|---|
| id | UUID (PK) | Auto-generated |
| username | String (unique, not null) | Used for login |
| password | String | BCrypt-encoded |
| email | String | Nullable |
| firstName, lastName | String | |
| roles | `Set<UserRoleName>` | Stored in `user_roles` join table (EAGER) |
| status | `UserStatus` | Default: ACTIVE |
| organizationId | UUID | Stored as plain column, no JPA FK |
| avatarUrl | String | Points to attachment preview URL |
| avatarData, avatarContentType, avatarFileName | byte[], String | Legacy direct-storage fields (superseded by Attachment) |
| emailVerified | boolean | Default: false |
| createdAt | LocalDateTime | Immutable |
| lastLoginAt | LocalDateTime | |
| preferences | `UserPreferences` | Lazy OneToOne (inverse side) |
| ~~mfaEnabled~~ | | **Commented out** — pending decision |

#### `UserPreferences` (`user_preferences` table)
Stores per-user UI and notification preferences: `theme` (SYSTEM/LIGHT/DARK), `emailNotifications`, `slackNotifications`, `breakingChangeAlerts`, `weeklyDigest`.  
Has a dual FK pattern: `userId` column (used for business logic) + a lazy `@OneToOne` join on the same column (read-only, `insertable = false, updatable = false`). Marked for **review**.

#### `UserRole` (`roles` table)
Simple lookup table mapping `UserRoleName` enum values. Auto-incremented `Long` PK. Currently only `USER` and `ADMIN` roles exist.

#### `Organization` (`organizations` table)
| Field | Notes |
|---|---|
| id (UUID PK) | |
| name (max 100) | |
| description (max 1000) | |
| createdBy (UUID) | Stores user ID |
| createdAt, updatedAt | Instant |
| members | CascadeAll + orphanRemoval → `OrganizationMember` |
| projects | CascadeAll + orphanRemoval → `Project` |

#### `OrganizationMember` (`organization_members` table)
Unique constraint: `(organization_id, user_id)`.  
Fields: `userId`, `email`, `fullName` (snapshot at invite time), `role` (OrgRole), `status` (OrgMemberStatus), `joinedAt`.  
**Review note:** fullName is a point-in-time snapshot and does not auto-sync with user profile changes.  
**Review note:** Only one role per user per org is currently supported due to the unique constraint.

#### `Project` (`projects` table)
Belongs to one `Organization` (ManyToOne, lazy). Fields: `name`, `description`, `active`, `isPublic` (`@JsonProperty("isPublic")`), `createdBy`, timestamps. CascadeAll to `ProjectMember` and `ProjectRepo`.

#### `ProjectMember` (`project_members` table)
Unique constraint: `(project_id, user_id)`.  
Fields: `userId`, `email` (snapshot), `fullName` (snapshot), `projectRole` (ProjectRole), `permissions` (stored as `project_member_permissions` element collection), `joinedAt`, `updatedAt`.  
**Review note:** whether to always source email/fullName from user service instead of snapshots is unresolved.  
**Review note:** Granular permissions model is not finalized.

#### `Repo` (`repos` table)
Unique constraint: `(provider, full_name)`.  
| Field | Notes |
|---|---|
| id (UUID PK) | |
| provider | RepoProvider enum |
| organizationId | UUID |
| name | String (display name) |
| fullName | String (e.g. `owner/repo`) |
| defaultBranch | String |
| accessToken | String — **⚠️ stored as plain text; encryption at rest not yet decided** |
| webhookSecret | String |
| webhookUrl | String |
| webhookStatus | WebhookStatus (default ACTIVE) |
| repoStatus | RepoStatus (default CONNECTED) |
| autoAnalyze | boolean (default true) |
| severityThreshold | Severity (nullable) |
| requiredApprovals | Integer (nullable) — **⚠️ approval gate count not yet decided** |
| lastAnalyzedAt | Instant (nullable) |
| connectedBy | UUID (not null) |
| createdAt, updatedAt | Instant |

**Note:** A `ConnectedRepo` entity previously existed but was merged entirely into `Repo`. The file `ConnectedRepo.java` still exists as an empty stub with a comment confirming the merge.

#### `ProjectRepo` (`project_repos` table)
Join table between `Project` and `Repo`. Unique constraint: `(project_id, repo_id)`. Tracks `linkedBy` (userId) and `linkedAt`.

#### `PullRequest` (`pull_requests` table)
Central entity for PR analysis.  
| Field | Notes |
|---|---|
| prNumber | Long |
| title, description | String |
| author | String |
| sourceBranch, targetBranch | String |
| status | PRStatus |
| analysisStatus | AnalysisStatus |
| analysisJobId | String (nullable) |
| analysisStartedAt, analysisCompletedAt | Instant |
| llmSummary | String (nullable) |
| llmConfidence | Double (nullable) |
| llmSuggestedActions | ElementCollection of String |
| totalAffectedServices | Integer |
| estimatedBlastRadius | Severity (nullable) |
| approvedBy, approvedAt, approvalComment | Approval tracking |
| blockedBy, blockedAt, blockReason | Block tracking |
| repo | ManyToOne → `Repo` |
| breakingChanges | OneToMany → `BreakingChange` (CascadeAll + orphanRemoval) |
| comments | OneToMany → `PRComment` (CascadeAll + orphanRemoval) |

#### `BreakingChange` (`breaking_changes` table)
| Field | Notes |
|---|---|
| type | BreakingChangeType |
| severity | Severity |
| apiEndpoint | String |
| description | String |
| recommendation | String |
| affectedServices | ElementCollection of String |
| diffSnippet | String |
| pullRequest | ManyToOne → `PullRequest` |

#### `PRComment` (`pr_comments` table)
Fields: `authorId` (UUID), `content` (String), `mentions` (ElementCollection of UUIDs), `createdAt`.  
Belongs to one `PullRequest` (ManyToOne).

#### `Invitation` (`invitations` table)
Fields: `email`, `roles` (Set<UserRoleName>), `organizationId`, `invitedByUserId`, `customMessage`, `status` (InvitationStatus), `token` (unique UUID string), `createdAt`, `expiresAt`, `acceptedAt`.  
**Review note:** Token is a plain `UUID.randomUUID().toString()` — not a signed JWT. Strategy should be coordinated with the auth module.

#### `Attachment` (`attachments` table)
Generic binary storage. Fields: `filename`, `mimeType`, `serviceOwner` (AttachmentServiceOwner enum), `ownerId` (UUID), `securityToken` (random UUID, rotated on replace), `data` (@Lob byte[]), `createdAt`.  
Access is controlled by securityToken — no authentication-layer enforcement is present yet.

---

## 4. Enumerations

| Enum | Values |
|---|---|
| `UserRoleName` | `USER`, `ADMIN` |
| `UserStatus` | `ACTIVE`, `INACTIVE`, `INVITED` |
| `OrgRole` | `ORG_OWNER`, `ORG_ADMIN`, `DEVELOPER`, `VIEWER` *(marked for review)* |
| `OrgMemberStatus` | Active/invited states — see enum file |
| `ProjectRole` | `PROJECT_ADMIN`, `MAINTAINER`, `CONTRIBUTOR`, `VIEWER` *(marked for review)* |
| `InvitationStatus` | `PENDING`, `ACCEPTED`, `EXPIRED` |
| `RepoProvider` | `GITHUB`, `GITLAB` (see enum file for full list) |
| `RepoStatus` | `CONNECTED` (default) |
| `WebhookStatus` | `ACTIVE` (default) |
| `AnalysisStatus` | `PENDING` (default) |
| `PRStatus` | See enum file |
| `BreakingChangeType` | See enum file |
| `Severity` | See enum file |
| `TokenType` | `ACCESS`, `REFRESH` |
| `Theme` | `SYSTEM`, `LIGHT`, `DARK` |
| `AttachmentServiceOwner` | `USER_AVATAR` (and potentially others — see enum file) |

---

## 5. Module Breakdown

### 5.1 Security Module (`security/`)

#### `JwtService`
Issues and validates JWT tokens using HMAC-SHA (jjwt 0.13.0). Reads secret and expiration from `autoint.jwt.secret`, `autoint.jwt.expiration`, `autoint.jwt.refresh-expiration`. Encodes `tokenType` claim (`ACCESS`/`REFRESH`) into every token. Provides: `generateTokenPair`, `generateAccessToken`, `generateRefreshToken`, `validateTokenForUser`, `isRefreshToken`, `isAccessToken`, `extractUsernameFromToken`.

**Security note:** A default JWT secret is present in `application.yaml`. This must be overridden via the `autoint.jwt.secret` environment variable in production.

#### `JwtAuthenticationFilter`
Per-request filter that extracts `Authorization: Bearer <token>`, validates it via `JwtService`, checks it is an ACCESS token (not REFRESH), loads `CustomUserDetails` via `CustomUserDetailsService`, and sets `SecurityContextHolder`. Applied before `UsernamePasswordAuthenticationFilter`.

#### `SecurityConfiguration`
- CSRF disabled (stateless API).
- Public endpoints: `/api/auth/**`, `/api/attachments/**`, `POST /webhooks/github`, `POST /webhooks/gitlab`.
- All other requests require authentication.
- Session policy: `STATELESS`.
- Password encoding: BCrypt.
- Method security: `@EnableMethodSecurity` is enabled.
- **Comment in source:** "⚠️ REVIEW LATER: coordinate with auth module" — security config is considered temporary/in-progress.

#### `AuthService`
- `registerUser`: creates a new `User` with role `USER` and a BCrypt-encoded password.
- `login`: delegates to Spring's `AuthenticationManager`, sets `SecurityContext`, returns a `TokenPair`.
- `refreshToken`: validates the refresh token, re-loads `UserDetails`, issues a new access token while preserving the original refresh token.

#### `CustomUserDetails` / `CustomUserDetailsService`
Wraps `User` entity for Spring Security. `CustomUserDetails` exposes `getId()` (UUID). `CustomUserDetailsService` loads by username and maps roles to `SimpleGrantedAuthority("ROLE_" + name())`.

#### `AuthenticatedUserContextService`
Helper bean that reads `CustomUserDetails` from `SecurityContextHolder` to expose `getCurrentUserId()` and `getCurrentOrganizationId()` — used across all controllers instead of `@AuthenticationPrincipal`.

#### `SessionService`
Stub service. `revokeAllUserSessions(UUID userId)` is empty. **Pending auth module integration.**

---

### 5.2 Authentication Controller (`/api/auth`)

| Method | Path | Action |
|---|---|---|
| POST | `/api/auth/register` | Register a new user |
| POST | `/api/auth/login` | Login → returns `TokenPair` |
| POST | `/api/auth/refresh-token` | Refresh access token |

---

### 5.3 User Module

**Controller:** `GET/PATCH /users/me`, `PATCH /users/me/preferences`, `POST /users/me/deactivate`, `GET /users`, `GET /users/{userId}`, `POST /users`, `PATCH /users/{userId}`, `POST /users/{userId}/deactivate`, `POST /users/{userId}/reactivate`, `POST /users/{userId}/delete`

**Service — `UserService`:**
- `getCurrentUser`: returns `UserResponse` for authenticated user.
- `updateCurrentUser`: updates firstName, lastName, avatarUrl (self-service).
- `updateUserPreferences`: upserts `UserPreferences` record.
- `selfDeactivate`: sets status to `INACTIVE`, revokes sessions (stub), sends deactivation email.
- `listUsers`: lists all users in same org; supports search (name/email) or status filter.
- `getUserById`: admins can view any user; non-admins can only view themselves.
- `createUser`: admin-only; sets org from admin's org; sends welcome or invitation email. **⚠️ REVIEW: passes `"Pending auth module"` as the invitation link when `sendInvitation = true`.**
- `updateUser`: admin-only; updates name/roles within same org; sends role-change email if roles changed.
- `deactivateUser` / `reactivateUser`: admin-only; same-org enforcement; sends status emails.
- `deleteUser`: admin-only; requires email confirmation; triggers session revocation. **⚠️ REVIEW: should trigger audit log anonymization.**

**Comment in source:** "// add authorization as pre-authorize for all controller or each endpoint" — role-based method security is not fully applied yet.

---

### 5.4 Invitation Module

**Controller:** `InvitationController` — paths under `/users/invitations`  
**Service — `InvitationService`:**
- `inviteUser`: admin-only; checks no duplicate pending invite or existing user for that email; creates `Invitation` with 7-day expiry; sends email with link.
- `listPendingInvitations`: lists PENDING invitations for org.
- `getInvitationById`: fetches full invitation details including org name and inviter display name.
- `revokeInvitation`: admin-only; marks invitation as EXPIRED.
- `resendInvitation`: admin-only; refreshes token + expiry; resends email.
- `acceptInvitation`: public (no auth required); creates `User` + `UserPreferences`; marks invitation ACCEPTED. **⚠️ REVIEW: returns placeholder `"PENDING_AUTH_MODULE"` for access/refresh tokens — token generation not wired up.**

**Constants:**
- `INVITATION_EXPIRY_DAYS` = 7
- `MAX_INVITES_PER_HOUR` = 20 (defined but **not enforced**)
- `MAX_RESENDS_PER_HOUR` = 5 (defined but **not enforced**)

---

### 5.5 Organization Module

**Controller:** `GET /organizations`, `POST /organizations`, `GET /organizations/{id}`, `PATCH /organizations/{id}`, `POST /organizations/{id}/delete`

**Service — `OrganizationService`:**
- `listMyOrganizations`: returns all orgs where caller is a member; supports search, role filter, sorted by createdAt desc.
- `createOrganization`: creates org, auto-adds creator as `ORG_OWNER`; publishes `OrganizationCreatedEvent`.
- `getOrganization`: requires caller to be an org member.
- `updateOrganization`: requires `ORG_OWNER` or `ORG_ADMIN`; publishes `OrganizationUpdatedEvent`.
- `deleteOrganization`: requires `ORG_OWNER`; name confirmation required; publishes `OrganizationDeletedEvent`. **⚠️ REVIEW: async side effects (archive artifacts, remove webhooks) not implemented.**

---

### 5.6 Organization Member Module

**Controller:** `OrganizationMemberController` — paths: `/organizations/{orgId}/members`  
**Service — `OrganizationMemberService`:**
- `listMembers`: org members can list; supports role/status filter, sorted by joinedAt desc.
- `addMember`: requires `ORG_ADMIN` or `ORG_OWNER`; user must already exist (by email); creates `OrganizationMember` in INVITED status. **⚠️ REVIEW: async email invitation strategy not decided.**
- `updateMemberRole`: requires `ORG_ADMIN` or `ORG_OWNER`; protects against owner self-downgrade; publishes `OrgMemberUpdatedEvent`.
- `removeMember`: requires `ORG_ADMIN` or `ORG_OWNER`; protects against removing last owner; publishes `OrgMemberRemovedEvent`.

---

### 5.7 Project Module

**Controller:** `GET/POST /organizations/{orgId}/projects`, `GET/PATCH /projects/{projectId}`, `POST /projects/{projectId}/delete`, `POST/GET /projects/{projectId}/repos`, `DELETE /projects/{projectId}/repos/{repoId}`

**Service — `ProjectService`:**
- `listProjects`: org members only; supports name search and active filter; sorted by createdAt desc.
- `createProject`: requires `ORG_ADMIN` or `ORG_OWNER`; optionally sets initial members; publishes `ProjectCreatedEvent`.
- `getProject`: public projects are open to all; private projects require org membership or project membership. **⚠️ REVIEW: full public project access rules not defined.**
- `updateProject`: requires org owner/admin or project admin; publishes `ProjectUpdatedEvent`.
- `deleteProject`: requires `ORG_ADMIN` or `ORG_OWNER`; name confirmation required; publishes `ProjectDeletedEvent`. **⚠️ REVIEW: archive_project_artifacts and remove_project_webhooks async side effects not implemented.**

---

### 5.8 Project Member Module

**Controller:** `ProjectMemberController` — paths: `/projects/{projectId}/members`  
**Service — `ProjectMemberService`:**
- `listProjectMembers`: org member or project member; supports role filter; sorted by joinedAt desc.
- `setProjectMember`: upsert — adds or updates member; requires org owner/admin or project admin; publishes `ProjectMemberChangedEvent` with ADDED/UPDATED change type.
- `removeProjectMember`: requires org owner/admin or project admin; publishes `ProjectMemberChangedEvent` with REMOVED change type.

---

### 5.9 Repository Module

**Controllers:**
- `RepoController`: `GET/PATCH/DELETE /repos/{repoId}`
- `ProjectController` handles repo-linking endpoints: `POST/GET /projects/{projectId}/repos`, `DELETE /projects/{projectId}/repos/{repoId}`

**Service — `RepoService`** (525 lines — largest service):
- `connectRepo`: creates a new `Repo` for an org; generates webhook secret; **⚠️ REVIEW: actual HTTP call to provider (GitHub/GitLab API) not yet implemented**; publishes `RepoConnectedEvent`.
- `disconnectRepo`: requires org owner/admin; publishes `RepoDisconnectedEvent`.
- `reconnectRepo`: reconnects a disconnected repo; publishes `RepoReconnectedEvent`.
- `addRepoToProject`: org owner/admin or project admin; validates org boundary (cross-org sharing not allowed); creates `ProjectRepo` link. **⚠️ REVIEW: verify_repository_access and start_initial_repository_scan async steps not implemented.**
- `removeRepoFromProject`: removes `ProjectRepo` link; requires management role.
- `listReposByProject`: org member access; returns all repos linked to a project.
- `getRepo`: requires org membership.
- `updateRepo`: resolves manageable org via linked projects; publishes `RepoUpdatedEvent`. **⚠️ REVIEW: pipeline and aiModel update logic not implemented.**
- `deleteRepo`: removes all `ProjectRepo` links, then deletes `Repo`; publishes `RepoDeletedEvent`. **⚠️ REVIEW: remove_repository_webhooks async step not implemented.**
- `testRepoConnection`: tests connectivity to repo provider.
- `refreshWebhook`: rotates webhook secret; publishes `WebhookRefreshedEvent`.

**Constants:** `DEFAULT_BRANCH = "main"`, `WEBHOOK_BASE_PATH_GITHUB`, `WEBHOOK_BASE_PATH_GITLAB`

---

### 5.10 Pull Request Module

**Service — `PullRequestService`** (372 lines):
- `listPullRequests`: filters by status, analysisStatus, breaking changes, severity, author, date range.
- `getPullRequest`: returns full PR details including breaking changes and comments.
- `analyzePR`: queues PR for analysis; publishes `PRAnalysisQueuedEvent`. **⚠️ REVIEW: actual LLM analysis not yet implemented.**
- `getAnalysisStatus`: returns current analysis status and metadata.
- `approvePR`: marks PR as approved with comment; publishes `PRApprovedEvent`.
- `blockPR`: blocks PR with reason; publishes `PRBlockedEvent`.
- `addComment`: adds comment with optional mentions; publishes `PRCommentAddedEvent`.

---

### 5.11 Webhook Module

**Controller — `WebhookController`:**
- `POST /webhooks/github` — handles GitHub webhook events (`X-GitHub-Event`, `X-Hub-Signature-256`)
- `POST /webhooks/gitlab` — handles GitLab webhook events (`X-Gitlab-Event`, `X-Gitlab-Token`)
- Both endpoints are **permit-all** in `SecurityConfiguration`.

**Service — `WebhookService`** (282 lines):
- `handleGitHubWebhook(eventType, signature, rawBody)` — **⚠️ STUB: all webhook handlers are empty**
- `handleGitLabWebhook(eventType, token, rawBody)` — **⚠️ STUB**
- Stub methods: `validateGitHubSignature()`, `validateGitLabToken()`, `handlePullRequestEvent()`, `handlePushEvent()`, etc.

---

### 5.12 Avatar Module

**Controller:** `AvatarController` (`/users/{userId}/avatar`)  
**Service — `AvatarService`:**
- `uploadAvatar`: validates file type (JPEG, PNG, WEBP) and size (max 5 MB); delegates storage to `AttachmentService` with `serviceOwner = USER_AVATAR`; updates `User.avatarUrl` with preview URL from attachment.
- `getAvatarImage` / `getAvatarContentType`: reads avatar by parsing the `avatarUrl` to extract `attachmentId` and `securityToken`, then calls `AttachmentService.download()`.
- `deleteAvatar`: removes all attachments for the user's avatar owner scope, clears user avatar fields.

**Note:** `User` entity still has legacy direct-storage fields (`avatarData`, `avatarContentType`, `avatarFileName`) which are nulled out when a new avatar is uploaded. These are vestigial and should be reviewed for removal.

---

### 5.13 Attachment Module

**Controller:** `AttachmentController` (`/api/attachments/**` — publicly accessible per security config)  
**Service — `AttachmentService`:**
- `upload`: saves binary + generates securityToken; returns preview URL in the form `/api/attachments/{id}?token={token}`.
- `download`: validates securityToken match; throws `AttachmentAccessDeniedException` on mismatch.
- `replace`: validates securityToken, updates binary, rotates securityToken.
- `deleteByOwner`: deletes all attachments for a given `(ownerId, serviceOwner)` combination.

**Security note:** The `/api/attachments/**` path is explicitly permit-all in `SecurityConfiguration`. Access control relies entirely on the `securityToken` query parameter in the URL. No auth-layer ownership check exists.

---

### 5.14 Email Module

**Service — `EmailService`:**
All methods are `@Async` (non-blocking). Uses `JavaMailSender` (SMTP) via `SimpleMailMessage` (plain text). Emails sent:
- `sendInvitationEmail(toEmail, invitationLink, customMessage)`
- `sendRoleChangedEmail(toEmail, newRoles)` — **⚠️ REVIEW: may not be needed, coordinate with auth module**
- `sendAccountDeactivatedEmail(toEmail)`
- `sendAccountReactivatedEmail(toEmail)`
- `sendWelcomeEmail(toEmail, firstName)`

All failures are swallowed and logged as warnings (not re-thrown). Email content is plain-text only — no HTML templates yet.

**Configuration — `MailConfiguration`:** Reads host, port, username, password, SMTP auth, and STARTTLS settings from `spring.mail.*` properties.

---

### 5.15 Async Configuration

`AsyncConfiguration` defines a `ThreadPoolTaskExecutor` bean named `taskExecutor`:
- Core pool: 4 threads
- Max pool: 16 threads
- Queue capacity: 100
- Thread name prefix: `autoint-async-`

---

### 5.16 Event System

All events are published via Spring's `ApplicationEventPublisher` (in-process). **No listeners are implemented yet.** Events are published as stubs for future integration with audit logs, webhooks, pipelines, and notification services.

| Event | Published by | Payload |
|---|---|---|
| `OrganizationCreatedEvent` | `OrganizationService.createOrganization` | orgId, orgName, createdBy |
| `OrganizationUpdatedEvent` | `OrganizationService.updateOrganization` | orgId, callerId |
| `OrganizationDeletedEvent` | `OrganizationService.deleteOrganization` | orgId, orgName, deletedBy, reason |
| `OrgMemberUpdatedEvent` | `OrganizationMemberService.updateMemberRole` | orgId, userId, newRole |
| `OrgMemberRemovedEvent` | `OrganizationMemberService.removeMember` | orgId, userId |
| `ProjectCreatedEvent` | `ProjectService.createProject` | projectId, orgId, callerId |
| `ProjectUpdatedEvent` | `ProjectService.updateProject` | projectId, callerId |
| `ProjectDeletedEvent` | `ProjectService.deleteProject` | projectId, orgId, callerId, reason |
| `ProjectMemberChangedEvent` | `ProjectMemberService` | projectId, userId, changeType (ADDED/UPDATED/REMOVED) |
| `RepoConnectedEvent` | `RepoService.connectRepo` | repoId, orgId, callerId |
| `RepoDisconnectedEvent` | `RepoService.disconnectRepo` | repoId, orgId, callerId |
| `RepoReconnectedEvent` | `RepoService.reconnectRepo` | repoId, orgId, callerId |
| `RepoUpdatedEvent` | `RepoService.updateRepo` | repoId, orgId, callerId |
| `RepoDeletedEvent` | `RepoService.deleteRepo` | repoId, orgId, callerId |
| `WebhookReceivedEvent` | `WebhookService` | repoId, eventType |
| `WebhookRefreshedEvent` | `RepoService.refreshWebhook` | repoId, orgId, callerId |
| `PRAnalysisQueuedEvent` | `PullRequestService.analyzePR` | prId, repoId, callerId |
| `PRApprovedEvent` | `PullRequestService.approvePR` | prId, repoId, callerId |
| `PRBlockedEvent` | `PullRequestService.blockPR` | prId, repoId, callerId |
| `PRCommentAddedEvent` | `PullRequestService.addComment` | prId, repoId, callerId |

---

## 6. API Endpoint Reference

### Auth (`/api/auth`)
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/api/auth/register` | Public | Register a new user |
| POST | `/api/auth/login` | Public | Login, receive TokenPair |
| POST | `/api/auth/refresh-token` | Public | Refresh access token |

### Users (`/users`)
| Method | Path | Description |
|---|---|---|
| GET | `/users/me` | Get current user profile |
| PATCH | `/users/me` | Update own profile |
| PATCH | `/users/me/preferences` | Update own preferences |
| POST | `/users/me/deactivate` | Self-deactivate account |
| GET | `/users` | List users in org (search/status filter) |
| GET | `/users/{userId}` | Get user by ID (admin or self) |
| POST | `/users` | Admin: create user |
| PATCH | `/users/{userId}` | Admin: update user |
| POST | `/users/{userId}/deactivate` | Admin: deactivate user |
| POST | `/users/{userId}/reactivate` | Admin: reactivate user |
| POST | `/users/{userId}/delete` | Admin: delete user (requires email confirmation) |

### Invitations (`/users/invitations`)
| Method | Path | Description |
|---|---|---|
| POST | `/users/invitations` | Admin: send invitation |
| GET | `/users/invitations` | Admin: list pending invitations |
| GET | `/users/invitations/{id}` | Get invitation details |
| POST | `/users/invitations/{id}/accept` | Public: accept invitation |
| POST | `/users/invitations/{id}/revoke` | Admin: revoke invitation |
| POST | `/users/invitations/{id}/resend` | Admin: resend invitation |

### Organizations (`/organizations`)
| Method | Path | Description |
|---|---|---|
| GET | `/organizations` | List my organizations |
| POST | `/organizations` | Create organization |
| GET | `/organizations/{id}` | Get organization detail |
| PATCH | `/organizations/{id}` | Update organization (owner/admin) |
| POST | `/organizations/{id}/delete` | Delete organization (owner, name confirmation) |

### Organization Members (`/organizations/{orgId}/members`)
| Method | Path | Description |
|---|---|---|
| GET | `/organizations/{orgId}/members` | List members |
| POST | `/organizations/{orgId}/members` | Add member (admin/owner) |
| PATCH | `/organizations/{orgId}/members/{userId}` | Update member role |
| DELETE | `/organizations/{orgId}/members/{userId}` | Remove member |

### Projects
| Method | Path | Description |
|---|---|---|
| GET | `/organizations/{orgId}/projects` | List projects in org |
| POST | `/organizations/{orgId}/projects` | Create project (org admin/owner) |
| GET | `/projects/{projectId}` | Get project detail |
| PATCH | `/projects/{projectId}` | Update project |
| POST | `/projects/{projectId}/delete` | Delete project (name confirmation) |

### Project Members (`/projects/{projectId}/members`)
| Method | Path | Description |
|---|---|---|
| GET | `/projects/{projectId}/members` | List project members |
| PUT/POST | `/projects/{projectId}/members/{userId}` | Set project member (upsert) |
| DELETE | `/projects/{projectId}/members/{userId}` | Remove project member |

### Repositories
| Method | Path | Description |
|---|---|---|
| POST | `/organizations/{orgId}/repos` | Connect repo to org |
| GET | `/repos/{repoId}` | Get repo detail |
| PATCH | `/repos/{repoId}` | Update repo |
| DELETE | `/repos/{repoId}` | Disconnect repo |
| POST | `/repos/{repoId}/reconnect` | Reconnect repo |
| POST | `/repos/{repoId}/test` | Test repo connection |
| POST | `/repos/{repoId}/webhook/refresh` | Refresh webhook secret |
| POST | `/projects/{projectId}/repos` | Link repo to project |
| GET | `/projects/{projectId}/repos` | List repos in project |
| DELETE | `/projects/{projectId}/repos/{repoId}` | Unlink repo from project |

### Pull Requests
| Method | Path | Description |
|---|---|---|
| GET | `/repos/{repoId}/pull-requests` | List PRs (with filters) |
| GET | `/repos/{repoId}/pull-requests/{prId}` | Get PR detail |
| POST | `/repos/{repoId}/pull-requests/{prId}/analyze` | Queue PR for analysis |
| GET | `/repos/{repoId}/pull-requests/{prId}/analysis-status` | Get analysis status |
| POST | `/repos/{repoId}/pull-requests/{prId}/approve` | Approve PR |
| POST | `/repos/{repoId}/pull-requests/{prId}/block` | Block PR |
| POST | `/repos/{repoId}/pull-requests/{prId}/comments` | Add comment |

### Webhooks (Public)
| Method | Path | Description |
|---|---|---|
| POST | `/webhooks/github` | GitHub webhook receiver |
| POST | `/webhooks/gitlab` | GitLab webhook receiver |

### Avatars (`/users/{userId}/avatar`)
| Method | Path | Description |
|---|---|---|
| POST | `/users/{userId}/avatar` | Upload avatar |
| GET | `/users/{userId}/avatar` | Get avatar image |
| DELETE | `/users/{userId}/avatar` | Delete avatar |

### Attachments (`/api/attachments/**`) — Public
| Method | Path | Description |
|---|---|---|
| GET | `/api/attachments/{id}?token=...` | Download attachment by ID + token |

---

## 7. Authorization Model

### System-Level Roles (`UserRoleName`)
- `ADMIN` — can manage users within own organization (create, update, deactivate, delete, invite).
- `USER` — standard authenticated user.

### Organization Roles (`OrgRole`)
- `ORG_OWNER` — full control; only role that can delete the organization; cannot remove self if last owner.
- `ORG_ADMIN` — can manage members, update org, manage projects.
- `DEVELOPER` — standard member (read access).
- `VIEWER` — read-only (same as DEVELOPER in current implementation).

### Project Roles (`ProjectRole`)
- `PROJECT_ADMIN` — can update project, manage members, link/unlink repos.
- `MAINTAINER`, `CONTRIBUTOR`, `VIEWER` — defined but not yet differentiated in access control logic.

### Access Escalation
- Org owner/admin can always manage any project in their org.
- Project admins can manage their project without being an org admin.

**⚠️ Review note:** `@EnableMethodSecurity` is enabled but `@PreAuthorize` is applied sparingly. Most authorization is performed inside service methods via explicit checks rather than declarative annotations.

---

## 8. Exception Handling

`GlobalExceptionHandler` covers all custom exceptions and returns structured JSON error responses:

| Exception | HTTP Status |
|---|---|
| `BadCredentialsException`, `UsernameNotFoundException` | 401 "Invalid username or password" |
| `UserNotFoundException`, `InvitationNotFoundException`, `OrganizationNotFoundException`, `OrganizationMemberNotFoundException`, `ProjectNotFoundException`, `ProjectMemberNotFoundException`, `ProjectRepoLinkNotFoundException`, `RepoNotFoundException`, `AvatarNotFoundException`, `AttachmentNotFoundException`, `PullRequestNotFoundException` | 404 |
| `UserAlreadyExistsException`, `InvitationAlreadyExistsException`, `MemberAlreadyInOrganizationException`, `RepoAlreadyLinkedException`, `RepoAlreadyConnectedException`, `AnalysisAlreadyInProgressException` | 409 |
| `ForbiddenActionException`, `AttachmentAccessDeniedException`, `InvalidWebhookSignatureException` | 403 |
| `InvitationExpiredException`, `InvalidPasswordException`, `NameMismatchException`, `RepoAlreadyDisconnectedException`, `RepoNotConnectedException`, `InvalidRepoCredentialsException`, `RepoBelongsToDifferentOrganizationException`, `BreakingChangeAcknowledgmentRequiredException` | 400 |
| `MethodArgumentNotValidException` | 400 with validation details |
| `MaxUploadSizeExceededException` | 400 "File size exceeds 5MB limit" |
| All other `Exception` | 500 |

---

## 9. Configuration Properties (Required)

```properties
# JWT
autoint.jwt.secret=<base64-encoded-secret>   # MUST be set in production
autoint.jwt.expiration=86400                 # 24 hours (default)
autoint.jwt.refresh-expiration=604800        # 2 weeks (default)

# Invitation / App base URL
autoint.invitation.base-url=${APP_BASE_URL:http://localhost:8080}
autoint.webhook.base-url=${APP_BASE_URL:http://localhost:8080}

# Avatar
autoint.avatar.max-size-bytes=5242880

# Database
spring.datasource.url=${DB_URL}
spring.datasource.driver-class-name=org.postgresql.Driver
spring.jpa.hibernate.ddl-auto=create

# Mail (SMTP)
spring.mail.host=${MAIL_HOST:localhost}
spring.mail.port=${MAIL_PORT:1025}
spring.mail.username=${MAIL_USERNAME}
spring.mail.password=${MAIL_PASSWORD}
spring.mail.properties.mail.smtp.auth=true
spring.mail.properties.mail.smtp.starttls.enable=true

# File upload
spring.servlet.multipart.max-file-size=5MB
spring.servlet.multipart.max-request-size=5MB
```

**Test configuration** (`application-test.yml`): uses H2 in-memory (`jdbc:h2:mem:testdb`) with `create-drop` DDL strategy and H2Dialect.

---

## 10. Pending Decisions & Open Items

These are explicit `⚠️ REVIEW LATER` markers found in the source code, plus inferred gaps from the analysis:

### 10.1 Authentication / Session
- [ ] **Token revocation / session storage**: `SessionService.revokeAllUserSessions()` is a no-op stub. No token blacklist or session store is implemented. Decision needed: stateless (JWT expiry only) vs. stateful (Redis blacklist, etc.).
- [ ] **Accept invitation token generation**: `acceptInvitation` returns `"PENDING_AUTH_MODULE"` placeholders instead of real tokens. Must be wired to `AuthService`.
- [ ] **Admin create user invitation link**: `UserService.createUser` passes `"Pending auth module"` as the invitation link when `sendInvitation = true`.
- [ ] **Invitation token strategy**: `Invitation.token` is a plain UUID string. Decide if it should be a signed, short-lived JWT.
- [ ] **MFA**: `User.mfaEnabled` is commented out. Decision pending.
- [ ] **`SecurityConfiguration`** is self-labeled as a temporary coordination point with the auth module.

### 10.2 Roles & Permissions
- [ ] **Review all roles and permissions**: Comments at the top of `UserService` and `InvitationService` flag this.
- [ ] **Single role per org member**: The unique constraint `(organization_id, user_id)` enforces one role per user per org.
- [ ] **ProjectRole differentiation**: MAINTAINER, CONTRIBUTOR, VIEWER have no behavioral difference from each other in current access control checks.
- [ ] **Granular project permissions**: `ProjectMember.permissions` is a free-text element collection with no enforcement logic.
- [ ] **Method-level security**: `@PreAuthorize` is used inconsistently. All endpoints should be audited for declarative authorization.

### 10.3 Data Integrity & Consistency
- [ ] **`OrganizationMember.fullName` / `ProjectMember.email` + `fullName` sync**: Stored as snapshots at join time; do not auto-update when the user updates their profile.
- [ ] **`UserPreferences` dual-FK pattern**: Both a plain `userId` UUID column and a `@OneToOne` join on the same column exist simultaneously. Should be simplified.
- [ ] **`User.organizationId` as plain column**: No JPA relationship, no FK constraint at the database level.

### 10.4 Repository / Secret Management
- [ ] **`Repo.accessToken` plain-text storage**: Comment in entity: "encryption at rest for accessToken not yet decided — stored as plain string for now." Must be addressed before production.
- [ ] **Actual provider API calls**: `RepoService.connectRepo` does not make any HTTP call to GitHub/GitLab to verify credentials. This is an explicit stub.
- [ ] **Branch strategy**: Comment in `Repo.defaultBranch` says "revise — 3 new branches or one branch". Branching model for repo integrations is not settled.
- [ ] **`Repo.requiredApprovals`**: Comment: "⚠️ REVIEW LATER: approval gate count not yet decided."

### 10.5 Pull Request & LLM Analysis
- [ ] **LLM analysis not implemented**: `PullRequestService.analyzePR` queues an event but contains no LLM integration. Comment: "actual LLM analysis not yet implemented."
- [ ] **`BreakingChangeAcknowledgmentRequiredException`**: Exception class and handler exist but the acknowledgment workflow is not implemented.
- [ ] **PR webhook ingestion**: `WebhookService` handlers for pull_request and push events are complete stubs.

### 10.6 Async Side Effects (Event Listeners Not Implemented)
- [ ] **Organization deletion**: archive artifacts + remove webhooks — no listener.
- [ ] **Project deletion**: archive artifacts + remove webhooks — no listener.
- [ ] **Repository deletion**: remove webhooks — no listener.
- [ ] **Repository connection**: verify access + trigger initial scan — no listener.
- [ ] **Repository update**: update pipeline + AI model config — no listener.
- [ ] **All other events** (22 total): published but unhandled.

### 10.7 Infrastructure / Messaging
- [ ] **RabbitMQ**: declared dependency; no queues, exchanges, or producers/consumers configured.
- [ ] **Kafka**: declared dependency; no topics, producers, or consumers configured.
- [ ] **WebFlux**: declared alongside the standard Web starter; unclear if reactive endpoints are planned.

### 10.8 Email
- [ ] **HTML email templates**: All emails are plain-text via `SimpleMailMessage`. No HTML templates implemented.
- [ ] **Rate limiting on invitations**: `MAX_INVITES_PER_HOUR = 20` and `MAX_RESENDS_PER_HOUR = 5` are defined but not enforced anywhere.

### 10.9 Attachment Security
- [ ] **`/api/attachments/**` is permit-all**: Any caller with the securityToken can download an attachment. No user-ownership validation at the HTTP layer.

### 10.10 Testing
- [ ] **Minimal test coverage**: Only 3 test classes exist: `AutointApplicationTests` (context load), `AuthIntegrationTest`, and `OrganizationProjectRepoIntegrationTest`. No unit tests for service or controller layers.
- [ ] **`ConnectedRepoService`**: Exists as an empty stub class with only imports.
- [ ] **`ddl-auto: create`**: Production config uses `create` (drops and recreates schema on startup). Should be `validate` or `none` in production.

### 10.11 Security Concerns
- [ ] **Default JWT secret in `application.yaml`**: A base64-encoded secret is present. This is a development convenience and must be overridden in production via the `autoint.jwt.secret` environment variable.
- [ ] **`Repo.accessToken` not encrypted**: See 10.4 above.
- [ ] **Webhook signature validation**: `WebhookService.validateGitHubSignature()` and `validateGitLabToken()` are stubs — webhook endpoints accept any payload without verification.

---

## 11. Project File Structure

```
autoint/
├── pom.xml
├── mvnw / mvnw.cmd
├── src/
│   ├── main/
│   │   ├── java/io/autoint/
│   │   │   ├── AutointApplication.java
│   │   │   ├── configuration/
│   │   │   │   ├── AsyncConfiguration.java
│   │   │   │   └── MailConfiguration.java
│   │   │   ├── constant/
│   │   │   │   ├── OrgConstants.java
│   │   │   │   ├── ProjectConstants.java
│   │   │   │   ├── RepoConstants.java
│   │   │   │   └── UserConstants.java
│   │   │   ├── controller/
│   │   │   │   ├── AuthController.java
│   │   │   │   ├── AttachmentController.java
│   │   │   │   ├── AvatarController.java
│   │   │   │   ├── InvitationController.java
│   │   │   │   ├── OrganizationController.java
│   │   │   │   ├── OrganizationMemberController.java
│   │   │   │   ├── ProjectController.java
│   │   │   │   ├── ProjectMemberController.java
│   │   │   │   ├── PullRequestController.java
│   │   │   │   ├── RepoController.java
│   │   │   │   ├── UserController.java
│   │   │   │   └── WebhookController.java
│   │   │   ├── enums/
│   │   │   │   ├── AnalysisStatus.java
│   │   │   │   ├── AttachmentServiceOwner.java
│   │   │   │   ├── BreakingChangeType.java
│   │   │   │   ├── InvitationStatus.java
│   │   │   │   ├── OrgMemberStatus.java
│   │   │   │   ├── OrgRole.java
│   │   │   │   ├── PRStatus.java
│   │   │   │   ├── ProjectRole.java
│   │   │   │   ├── RepoProvider.java
│   │   │   │   ├── RepoStatus.java
│   │   │   │   ├── Severity.java
│   │   │   │   ├── Theme.java
│   │   │   │   ├── TokenType.java
│   │   │   │   ├── UserRoleName.java
│   │   │   │   ├── UserStatus.java
│   │   │   │   └── WebhookStatus.java
│   │   │   ├── event/
│   │   │   │   ├── OrgMemberRemovedEvent.java
│   │   │   │   ├── OrgMemberUpdatedEvent.java
│   │   │   │   ├── OrganizationCreatedEvent.java
│   │   │   │   ├── OrganizationDeletedEvent.java
│   │   │   │   ├── OrganizationUpdatedEvent.java
│   │   │   │   ├── PRAnalysisQueuedEvent.java
│   │   │   │   ├── PRApprovedEvent.java
│   │   │   │   ├── PRBlockedEvent.java
│   │   │   │   ├── PRCommentAddedEvent.java
│   │   │   │   ├── ProjectCreatedEvent.java
│   │   │   │   ├── ProjectDeletedEvent.java
│   │   │   │   ├── ProjectMemberChangedEvent.java
│   │   │   │   ├── ProjectUpdatedEvent.java
│   │   │   │   ├── RepoConnectedEvent.java
│   │   │   │   ├── RepoDeletedEvent.java
│   │   │   │   ├── RepoDisconnectedEvent.java
│   │   │   │   ├── RepoReconnectedEvent.java
│   │   │   │   ├── RepoUpdatedEvent.java
│   │   │   │   ├── WebhookReceivedEvent.java
│   │   │   │   └── WebhookRefreshedEvent.java
│   │   │   ├── exception/
│   │   │   │   ├── AnalysisAlreadyInProgressException.java
│   │   │   │   ├── AttachmentAccessDeniedException.java
│   │   │   │   ├── AttachmentNotFoundException.java
│   │   │   │   ├── AvatarNotFoundException.java
│   │   │   │   ├── BreakingChangeAcknowledgmentRequiredException.java
│   │   │   │   ├── ForbiddenActionException.java
│   │   │   │   ├── GlobalExceptionHandler.java
│   │   │   │   ├── InvalidPasswordException.java
│   │   │   │   ├── InvalidRepoCredentialsException.java
│   │   │   │   ├── InvalidWebhookSignatureException.java
│   │   │   │   ├── InvitationAlreadyExistsException.java
│   │   │   │   ├── InvitationExpiredException.java
│   │   │   │   ├── InvitationNotFoundException.java
│   │   │   │   ├── MemberAlreadyInOrganizationException.java
│   │   │   │   ├── NameMismatchException.java
│   │   │   │   ├── OrganizationMemberNotFoundException.java
│   │   │   │   ├── OrganizationNotFoundException.java
│   │   │   │   ├── ProjectMemberNotFoundException.java
│   │   │   │   ├── ProjectNotFoundException.java
│   │   │   │   ├── ProjectRepoLinkNotFoundException.java
│   │   │   │   ├── PullRequestNotFoundException.java
│   │   │   │   ├── RepoBelongsToDifferentOrganizationException.java
│   │   │   │   ├── RepoAlreadyConnectedException.java
│   │   │   │   ├── RepoAlreadyDisconnectedException.java
│   │   │   │   ├── RepoAlreadyLinkedException.java
│   │   │   │   ├── RepoNotConnectedException.java
│   │   │   │   ├── RepoNotFoundException.java
│   │   │   │   ├── UserAlreadyExistsException.java
│   │   │   │   └── UserNotFoundException.java
│   │   │   ├── model/
│   │   │   │   ├── dto/
│   │   │   │   │   ├── TokenPair.java
│   │   │   │   │   ├── request/  (request DTOs)
│   │   │   │   │   └── response/ (response DTOs)
│   │   │   │   └── entity/
│   │   │   │       ├── Attachment.java
│   │   │   │       ├── BreakingChange.java
│   │   │   │       ├── ConnectedRepo.java  ← empty stub (merged into Repo)
│   │   │   │       ├── Invitation.java
│   │   │   │       ├── Organization.java
│   │   │   │       ├── OrganizationMember.java
│   │   │   │       ├── PRComment.java
│   │   │   │       ├── Project.java
│   │   │   │       ├── ProjectMember.java
│   │   │   │       ├── ProjectRepo.java
│   │   │   │       ├── PullRequest.java
│   │   │   │       ├── Repo.java
│   │   │   │       ├── User.java
│   │   │   │       ├── UserPreferences.java
│   │   │   │       └── UserRole.java
│   │   │   ├── repository/
│   │   │   │   ├── AttachmentRepository.java
│   │   │   │   ├── BreakingChangeRepository.java
│   │   │   │   ├── ConnectedRepoRepository.java
│   │   │   │   ├── InvitationRepository.java
│   │   │   │   ├── OrganizationMemberRepository.java
│   │   │   │   ├── OrganizationRepository.java
│   │   │   │   ├── PRCommentRepository.java
│   │   │   │   ├── ProjectMemberRepository.java
│   │   │   │   ├── ProjectRepository.java
│   │   │   │   ├── ProjectRepoRepository.java
│   │   │   │   ├── PullRequestRepository.java
│   │   │   │   ├── RepoRepository.java
│   │   │   │   ├── UserPreferencesRepository.java
│   │   │   │   └── UserRepository.java
│   │   │   ├── security/
│   │   │   │   ├── auth/
│   │   │   │   │   ├── AuthService.java
│   │   │   │   │   ├── CustomUserDetails.java
│   │   │   │   │   ├── CustomUserDetailsService.java
│   │   │   │   │   └── SessionService.java  ← stub
│   │   │   │   ├── config/
│   │   │   │   │   └── SecurityConfiguration.java
│   │   │   │   ├── context/
│   │   │   │   │   └── AuthenticatedUserContextService.java
│   │   │   │   └── jwt/
│   │   │   │       ├── JwtAuthenticationFilter.java
│   │   │   │       └── JwtService.java
│   │   │   └── service/
│   │   │       ├── AttachmentService.java
│   │   │       ├── AvatarService.java
│   │   │       ├── ConnectedRepoService.java  ← empty stub
│   │   │       ├── EmailService.java
│   │   │       ├── InvitationService.java
│   │   │       ├── OrganizationMemberService.java
│   │   │       ├── OrganizationService.java
│   │   │       ├── ProjectMemberService.java
│   │   │       ├── ProjectService.java
│   │   │       ├── PullRequestService.java
│   │   │       ├── RepoService.java
│   │   │       ├── UserService.java
│   │   │       └── WebhookService.java
│   │   └── resources/
│   │       └── application.yaml
│   └── test/
│       ├── java/io/autoint/
│       │   ├── AutointApplicationTests.java
│       │   ├── AuthIntegrationTest.java
│       │   └── OrganizationProjectRepoIntegrationTest.java
│       └── resources/
│           └── application-test.yml
└── .mvn/wrapper/maven-wrapper.properties
```

---

## 12. Key Architectural Decisions Made

1. **Stateless JWT authentication** with separate access and refresh tokens, distinguished by a `tokenType` claim. `JwtAuthenticationFilter` rejects REFRESH tokens for regular API calls.
2. **In-process Spring events** for cross-module communication (currently 20 events published; no listeners implemented — intended for future audit, webhook, and pipeline systems).
3. **Organization scoping** via `User.organizationId` (plain UUID column, not a JPA relationship) — lightweight but loses referential integrity at the DB level.
4. **Attachment pattern**: Generic binary storage with a `serviceOwner` discriminator and security-token-based access control, reused for avatars and future attachment types.
5. **Snapshot strategy for member display names**: email and fullName are copied to `OrganizationMember` and `ProjectMember` at join time. Trade-off: performance vs. consistency — **not yet confirmed as final**.
6. **Confirmation strings for destructive operations**: Delete org and delete project both require the name to be typed in the request body as a safety guard.
7. **Asynchronous email delivery** via `@Async` + custom thread pool; failures are logged and swallowed (fire-and-forget).
8. **Dual database support**: PostgreSQL for production, H2 for tests, configured via Spring profiles.
9. **Repo as unified entity**: `ConnectedRepo` was merged into `Repo`, which now carries both connection metadata (accessToken, webhookSecret, webhookUrl, repoStatus, webhookStatus) and analysis configuration (autoAnalyze, severityThreshold, requiredApprovals).
10. **Webhook endpoints are public**: `/webhooks/github` and `/webhooks/gitlab` are permit-all; request authenticity is intended to be verified via signature/token validation in `WebhookService` (currently stubbed).
