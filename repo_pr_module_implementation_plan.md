# Implementation Plan: Repository & Pull Request Management Module
**Project:** AutoInt Backend
**Package root:** `io.autoint`
**Source root:** `src/main/java/io/autoint/`

---

## AGENT CONTEXT INSTRUCTIONS

Before writing any code, the agent must internalize the following rules from the existing project:

- **Package structure:** all files go under `io.autoint` following the existing layout: `controller`, `service`, `repository`, `model/entity`, `model/dto/request`, `model/dto/response`, `enums`, `constant`, `event`, `exception`
- **Controllers:** zero business logic — receive request, call service, return `ResponseEntity<T>`
- **Services:** all business logic, all DB coordination, all validation lives here
- **Repositories:** extend `JpaRepository<Entity, UUID>`, DB operations only
- **Entities:** never returned directly from controllers or services — always map to DTOs
- **No pagination anywhere in this project** — all list endpoints return `List<T>`, never `Page<T>` or paginated wrappers
- **No rate limiting** — ignore all `rateLimited` and `rateLimitRule` fields in the spec
- **Authentication:** JWT-based.
Use this to get authenticated user (found in code): 
    @PreAuthorize("hasRole('USER')")
            @AuthenticationPrincipal CustomUserDetails userDetails)
        UUID userId = userDetails.getId();
 Never decode tokens manually in business code.
- **RBAC:** roles in the spec (`ADMIN`, `USER`) refer to `UserRoleName` enum values already in the project (`ADMIN`, `USER`). Role checks are done in the service layer by loading the caller's user record and checking `user.getRoles()`. Use `@PreAuthorize` for each endpoint to ensure security.
You cann add roles if u want to manage security and role based access
- **Soft delete pattern:** disconnecting a repo is a soft delete — set a status field, do not hard delete the record
- **Hard delete pattern:** only with explicit confirmation (see `deleteUser` in `UserService` as reference)
- **Delete with body:** use `POST /{id}/disconnect` pattern (not `DELETE` with body) for operations requiring a request body — consistent with existing `POST /{id}/delete` pattern in the project
- **Async side effects:** publish Spring `ApplicationEvent` via `ApplicationEventPublisher` after the main operation. All event classes are plain POJOs. No listeners yet — leave a `// ⚠️ REVIEW LATER: [effect name] not yet implemented` comment on every `publishEvent(...)` call
- **Email sending:** always `@Async` — never blocks HTTP response
- **Error format:** all exceptions extend `RuntimeException`. `GlobalExceptionHandler` maps them to structured JSON. Follow the existing handler structure exactly.
- **Naming:** use `ConnectedRepo` as the entity name for a repo connected to AutoInt — distinct from the existing `Repo` entity (which is a git repo linked to a Project in the org/project module). These are two separate concepts.
- **`⚠️ REVIEW LATER` comments:** any field, method, or behavior marked in this plan must have a matching comment in code
- **Credential security:** `accessToken` is sensitive — never log it, never return it in any response DTO, store encrypted. Encryption strategy: `// ⚠️ REVIEW LATER: encryption at rest for accessToken not yet decided — store as plain string for now with a clear comment`
- **Webhook secret:** auto-generate using `UUID.randomUUID().toString()` if not provided by caller

---

## SPEC DECISIONS & DEVIATIONS

The following items from the original spec are modified to match project rules:

| Spec item | Decision |
|-----------|----------|
| Pagination on list endpoints | **Removed** — return plain `List<T>` |
| Rate limiting | **Removed** — ignored entirely |
| `DELETE /repositories/{id}` with body | **Changed** to `POST /repositories/{id}/disconnect` for body support |
| `accessToken` returned in any response | **Never** — strip from all response DTOs |
| `webhookSecret` returned in `connectRepository` response | **Yes** — only returned once at connect time and on webhook refresh |
| `analyzePullRequest` returns `202` | **Keep 202** — this is an async trigger, not a sync operation |
| `disconnectRepository` body field `deleteAnalysisHistory` | **Keep** — passed to service, service handles accordingly |

---

## ENDPOINTS SUMMARY (after spec deviations applied)

```
POST   /repositories                                      connect a new repo
GET    /repositories                                      list connected repos
GET    /repositories/{repositoryId}                       get repo details
PATCH  /repositories/{repositoryId}                       update repo settings
POST   /repositories/{repositoryId}/disconnect            disconnect repo (soft delete, with optional body)
POST   /repositories/{repositoryId}/reconnect             reconnect disconnected repo
POST   /repositories/{repositoryId}/webhook/refresh       regenerate webhook secret
POST   /repositories/{repositoryId}/test                  test credentials and webhook

GET    /repositories/{repositoryId}/pull-requests         list PRs for a repo
GET    /pull-requests/{prId}                              get PR detail with analysis
POST   /pull-requests/{prId}/analyze                      trigger manual analysis
GET    /pull-requests/{prId}/analysis/status              get analysis progress
POST   /pull-requests/{prId}/approve                      approve PR (override block)
POST   /pull-requests/{prId}/block                        block PR from merging
POST   /pull-requests/{prId}/comments                     add internal comment
GET    /pull-requests/{prId}/comments                     list internal comments

POST   /webhooks/github                                   GitHub webhook handler (no auth)
POST   /webhooks/gitlab                                   GitLab webhook handler (no auth)
```

---

## Section 1: Enums

### `enums/RepoStatus.java`
Values: `CONNECTED`, `DISCONNECTED`, `SCANNING`, `ERROR`

### `enums/PRStatus.java`
Values: `OPEN`, `CLOSED`, `MERGED`

### `enums/AnalysisStatus.java`
Values: `PENDING`, `IN_PROGRESS`, `COMPLETED`, `FAILED`

### `enums/BreakingChangeType.java`
Values: `MAJOR`, `MINOR`, `SEMANTIC`

### `enums/Severity.java`
Values: `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`

### `enums/WebhookStatus.java`
Values: `ACTIVE`, `FAILED`

### `enums/GitProvider.java`
Values: `GITHUB`, `GITLAB`
> Note: `RepoProvider` already exists in the org/project module — check if it covers the same values. If yes, reuse it and skip creating `GitProvider`. Use github and gitlab only and delete others (if exist)

---

## Section 2: Entities

### `model/entity/ConnectedRepo.java`
- `@Entity`, `@Table(name = "connected_repos")`
- Fields:
  - `id` — `UUID`, `@Id`, `@GeneratedValue(strategy = GenerationType.UUID)`
  - `organizationId` — `UUID`, `@Column(nullable = false)` — the org this repo belongs to
  - `projectId` — `UUID`, `@Column(nullable = true)` — optional link to an AutoInt Project — `// ⚠️ REVIEW LATER: link to Project entity not yet finalized`
  - `name` — `String`, `@Column(nullable = false)`
  - `fullName` — `String`, `@Column(nullable = false)` (e.g. `org/repo`)
  - `repositoryUrl` — `String`, `@Column(nullable = false)`
  - `defaultBranch` — `String`, `@Column(nullable = false)`, default `"main"`
  - `provider` — `RepoProvider` (reuse existing enum), `@Enumerated(EnumType.STRING)`, `@Column(nullable = false)`
  - `webhookSecret` — `String`, `@Column(nullable = false)`
  - `webhookUrl` — `String`, `@Column(nullable = false)` — the AutoInt endpoint URL registered with the provider
  - `webhookStatus` — `WebhookStatus`, `@Enumerated(EnumType.STRING)`, `@Column(nullable = false)`, default `ACTIVE`
  - `status` — `RepoStatus`, `@Enumerated(EnumType.STRING)`, `@Column(nullable = false)`, default `CONNECTED`
  - `autoAnalyze` — `boolean`, `@Column(nullable = false)`, default `true`
  - `severityThreshold` — `Severity`, `@Enumerated(EnumType.STRING)`, nullable
  - `requiredApprovals` — `Integer`, nullable
  - `lastAnalyzedAt` — `Instant`, nullable
  - `connectedBy` — `UUID`, `@Column(nullable = false)` — userId who connected the repo
  - `createdAt` — `Instant`, `@CreationTimestamp`, `@Column(nullable = false, updatable = false)`
  - `updatedAt` — `Instant`, `@UpdateTimestamp`, `@Column(nullable = false)`
  - `pullRequests` — `List<PullRequest>`, `@OneToMany(mappedBy = "connectedRepo", cascade = CascadeType.ALL, orphanRemoval = true)`

### `model/entity/PullRequest.java`
- `@Entity`, `@Table(name = "pull_requests")`
- Fields:
  - `id` — `UUID`, `@Id`, `@GeneratedValue(strategy = GenerationType.UUID)`
  - `connectedRepo` — `ConnectedRepo`, `@ManyToOne(fetch = FetchType.LAZY)`, `@JoinColumn(name = "connected_repo_id", nullable = false)`
  - `prNumber` — `Integer`, `@Column(nullable = false)`
  - `title` — `String`, `@Column(nullable = false)`
  - `description` — `String`, `@Column(length = 5000)`, nullable
  - `author` — `String`, `@Column(nullable = false)` (git username of PR author)
  - `sourceBranch` — `String`, `@Column(nullable = false)`
  - `targetBranch` — `String`, `@Column(nullable = false)`
  - `status` — `PRStatus`, `@Enumerated(EnumType.STRING)`, `@Column(nullable = false)`
  - `analysisStatus` — `AnalysisStatus`, `@Enumerated(EnumType.STRING)`, `@Column(nullable = false)`, default `PENDING`
  - `analysisJobId` — `UUID`, nullable — tracks the queued async job
  - `analysisStartedAt` — `Instant`, nullable
  - `analysisCompletedAt` — `Instant`, nullable
  - `approvedBy` — `UUID`, nullable — userId
  - `approvedAt` — `Instant`, nullable
  - `approvalComment` — `String`, nullable
  - `blockedBy` — `UUID`, nullable — userId
  - `blockedAt` — `Instant`, nullable
  - `blockReason` — `String`, nullable
  - `llmSummary` — `String`, `@Column(length = 5000)`, nullable
  - `llmConfidence` — `Double`, nullable (0.0 to 1.0)
  - `llmSuggestedActions` — `List<String>`, `@ElementCollection`, stored in `pr_suggested_actions`
  - `totalAffectedServices` — `Integer`, nullable
  - `estimatedBlastRadius` — `Severity`, `@Enumerated(EnumType.STRING)`, nullable
  - `createdAt` — `Instant`, `@CreationTimestamp`
  - `updatedAt` — `Instant`, `@UpdateTimestamp`
  - `breakingChanges` — `List<BreakingChange>`, `@OneToMany(mappedBy = "pullRequest", cascade = CascadeType.ALL, orphanRemoval = true)`
  - `comments` — `List<PRComment>`, `@OneToMany(mappedBy = "pullRequest", cascade = CascadeType.ALL, orphanRemoval = true)`

### `model/entity/BreakingChange.java`
- `@Entity`, `@Table(name = "breaking_changes")`
- Fields:
  - `id` — `UUID`, `@Id`, `@GeneratedValue(strategy = GenerationType.UUID)`
  - `pullRequest` — `PullRequest`, `@ManyToOne(fetch = FetchType.LAZY)`, `@JoinColumn(name = "pull_request_id", nullable = false)`
  - `type` — `BreakingChangeType`, `@Enumerated(EnumType.STRING)`, `@Column(nullable = false)`
  - `severity` — `Severity`, `@Enumerated(EnumType.STRING)`, `@Column(nullable = false)`
  - `apiEndpoint` — `String`, `@Column(nullable = false)`
  - `description` — `String`, `@Column(length = 2000)` — LLM-generated explanation
  - `recommendation` — `String`, `@Column(length = 2000)` — LLM-generated fix
  - `affectedServices` — `List<String>`, `@ElementCollection`, stored in `breaking_change_affected_services`
  - `diffSnippet` — `String`, `@Column(length = 5000)`, nullable
  - `createdAt` — `Instant`, `@CreationTimestamp`

### `model/entity/PRComment.java`
- `@Entity`, `@Table(name = "pr_comments")`
- Fields:
  - `id` — `UUID`, `@Id`, `@GeneratedValue(strategy = GenerationType.UUID)`
  - `pullRequest` — `PullRequest`, `@ManyToOne(fetch = FetchType.LAZY)`, `@JoinColumn(name = "pull_request_id", nullable = false)`
  - `authorId` — `UUID`, `@Column(nullable = false)` — userId of commenter
  - `content` — `String`, `@Column(nullable = false, length = 5000)`
  - `mentions` — `List<UUID>`, `@ElementCollection`, stored in `pr_comment_mentions`
  - `createdAt` — `Instant`, `@CreationTimestamp`

---

## Section 3: JPA Repositories

### `repository/ConnectedRepoRepository.java`
- `findById(UUID id)` → `Optional<ConnectedRepo>` (inherited)
- `findByOrganizationId(UUID orgId)` → `List<ConnectedRepo>`
- `findByOrganizationIdAndStatus(UUID orgId, RepoStatus status)` → `List<ConnectedRepo>`
- `findByOrganizationIdAndProvider(UUID orgId, RepoProvider provider)` → `List<ConnectedRepo>`
- `existsByOrganizationIdAndFullName(UUID orgId, String fullName)` → `boolean` — used to prevent duplicate connections
- `findByOrganizationIdAndFullName(UUID orgId, String fullName)` → `Optional<ConnectedRepo>`

### `repository/PullRequestRepository.java`
- `findByConnectedRepoId(UUID repoId)` → `List<PullRequest>`
- `findByConnectedRepoIdAndStatus(UUID repoId, PRStatus status)` → `List<PullRequest>`
- `findByConnectedRepoIdAndAnalysisStatus(UUID repoId, AnalysisStatus status)` → `List<PullRequest>`
- `findById(UUID id)` → `Optional<PullRequest>` (inherited)
- `countByConnectedRepoIdAndAnalysisStatusCompleted(UUID repoId)` — derive query or `@Query`
- `existsByConnectedRepoIdAndPrNumber(UUID repoId, int prNumber)` → `boolean`

### `repository/BreakingChangeRepository.java`
- `findByPullRequestId(UUID prId)` → `List<BreakingChange>`
- `countByPullRequestId(UUID prId)` → `long`

### `repository/PRCommentRepository.java`
- `findByPullRequestId(UUID prId)` → `List<PRComment>`
- `findByPullRequestIdOrderByCreatedAtAsc(UUID prId)` → `List<PRComment>`

---

## Section 4: DTOs

### Request DTOs (`model/dto/request/`)

#### `ConnectRepoRequest.java`
```
provider             RepoProvider    @NotNull
repositoryUrl        String          @NotBlank @URL
accessToken          String          @NotBlank
webhookSecret        String          nullable  (auto-generated if null)
autoAnalyze          Boolean         nullable  (default true in service)
```

#### `UpdateConnectedRepoRequest.java`
All fields optional (PATCH semantics):
```
autoAnalyze          Boolean         nullable
enableAutoMergeBlock Boolean         nullable
severityThreshold    Severity        nullable
requiredApprovals    Integer         nullable  @Min(0)
```

#### `DisconnectRepoRequest.java`
```
deleteAnalysisHistory   Boolean   nullable  (default false in service)
```

#### `ReconnectRepoRequest.java`
```
accessToken   String   nullable  (only provide if credentials changed)
```

#### `AnalyzePRRequest.java`
```
forceReanalyze   Boolean   nullable  (default false)
```

#### `ApprovePRRequest.java`
```
comment                    String    nullable
acknowledgeBreakingChanges Boolean   @NotNull
```

#### `BlockPRRequest.java`
```
reason   String   @NotBlank
```

#### `AddPRCommentRequest.java`
```
content    String       @NotBlank @Size(max=5000)
mentions   List<UUID>   nullable
```

---

### Response DTOs (`model/dto/response/`)

#### `ConnectedRepoSummaryResponse.java`
Used in `GET /repositories`:
```
id                      UUID
name                    String
provider                String
fullName                String
status                  String
lastAnalyzedAt          Instant (nullable)
totalPRsAnalyzed        int
breakingChangesDetected int
createdAt               Instant
```

#### `ConnectedRepoDetailResponse.java`
Used in `GET /repositories/{id}`, `POST /repositories/connect`, `PATCH`, reconnect:
```
id                   UUID
name                 String
provider             String
fullName             String
repositoryUrl        String
defaultBranch        String
webhookUrl           String
webhookStatus        String
autoAnalyze          boolean
dependencyCount      int     // ⚠️ REVIEW LATER: dependency scanning not yet implemented, return 0
apiEndpointCount     int     // ⚠️ REVIEW LATER: API endpoint scanning not yet implemented, return 0
lastAnalyzedAt       Instant (nullable)
createdAt            Instant
settings             ConnectedRepoSettingsResponse
```

#### `ConnectedRepoSettingsResponse.java`
Nested in `ConnectedRepoDetailResponse`:
```
enableAutoMergeBlock   boolean
severityThreshold      String (nullable)
requiredApprovals      Integer (nullable)
```

#### `WebhookRefreshResponse.java`
Used in `POST /repositories/{id}/webhook/refresh`:
```
webhookUrl      String
webhookSecret   String
```

#### `ConnectRepoResponse.java`
Used only in `POST /repositories/connect` — includes webhookSecret (only time it is returned):
```
repositoryId    UUID
name            String
provider        String
webhookUrl      String
webhookSecret   String
status          String
createdAt       Instant
```

#### `RepoConnectionTestResponse.java`
Used in `POST /repositories/{id}/test`:
```
credentialsValid      boolean
webhookReachable      boolean
lastWebhookDelivery   Instant (nullable)
permissions           List<String>
```

#### `PullRequestSummaryResponse.java`
Used in `GET /repositories/{id}/pull-requests`:
```
id                   UUID
prNumber             int
title                String
author               String
status               String
analysisStatus       String
breakingChangesCount int
highestSeverity      String (nullable)
createdAt            Instant
analyzedAt           Instant (nullable)
```

#### `PullRequestDetailResponse.java`
Used in `GET /pull-requests/{prId}`:
```
id                    UUID
repositoryId          UUID
repositoryName        String
prNumber              int
title                 String
description           String (nullable)
author                String
sourceBranch          String
targetBranch          String
status                String
analysisStatus        String
analysisStartedAt     Instant (nullable)
analysisCompletedAt   Instant (nullable)
breakingChanges       List<BreakingChangeResponse>
dependencyImpact      DependencyImpactResponse
llmAnalysis           LLMAnalysisResponse
```

#### `BreakingChangeResponse.java`
Nested in `PullRequestDetailResponse`:
```
id                UUID
type              String
severity          String
apiEndpoint       String
description       String
recommendation    String
affectedServices  List<String>
diffSnippet       String (nullable)
```

#### `DependencyImpactResponse.java`
Nested in `PullRequestDetailResponse`:
```
totalAffectedServices   int
criticalServices        List<String>   // ⚠️ REVIEW LATER: criticalServices sourced from dependency mapper — return empty list for now
estimatedBlastRadius    String (nullable)
```

#### `LLMAnalysisResponse.java`
Nested in `PullRequestDetailResponse`:
```
summary          String (nullable)
confidence       Double (nullable)
suggestedActions List<String>
```

#### `AnalysisStatusResponse.java`
Used in `GET /pull-requests/{prId}/analysis/status`:
```
status               String
progress             int (0-100)
currentStep          String (nullable)
startedAt            Instant (nullable)
estimatedCompletion  Instant (nullable)
```

#### `AnalyzeQueuedResponse.java`
Used in `POST /pull-requests/{prId}/analyze` (202):
```
message                  String
analysisJobId            UUID
estimatedCompletionTime  Instant   // ⚠️ REVIEW LATER: estimation logic not yet implemented — return Instant.now().plus(5 minutes) as placeholder
```

#### `PRApprovalResponse.java`
```
message      String
approvedBy   String
approvedAt   Instant
```

#### `PRCommentResponse.java`
```
commentId   UUID
content     String
authorId    UUID
createdAt   Instant
```

---

## Section 5: Exceptions

| File | HTTP | When |
|------|------|------|
| `ConnectedRepoNotFoundException.java` | 404 | Repo ID not found |
| `RepoAlreadyConnectedException.java` | 409 | Same fullName already connected in this org |
| `RepoNotConnectedException.java` | 400 | Trying to reconnect a repo that is not disconnected |
| `RepoAlreadyDisconnectedException.java` | 400 | Trying to disconnect an already disconnected repo |
| `PullRequestNotFoundException.java` | 404 | PR ID not found |
| `AnalysisAlreadyInProgressException.java` | 409 | PR already being analyzed |
| `InvalidWebhookSignatureException.java` | 401 | Webhook HMAC validation fails |
| `InvalidRepoCredentialsException.java` | 400 | Access token rejected by provider |
| `BreakingChangeAcknowledgmentRequiredException.java` | 400 | Approving PR with breaking changes without `acknowledgeBreakingChanges = true` |

Add `@ExceptionHandler` for each in the existing `GlobalExceptionHandler.java`. Do NOT recreate the whole file — only add new handlers following the same structure already there.

---

## Section 6: Services

### `service/ConnectedRepoService.java`

| Method | Description |
|--------|-------------|
| `connectRepo(UUID callerId, ConnectRepoRequest req)` | Load caller's org. Check `existsByOrganizationIdAndFullName` — throw `RepoAlreadyConnectedException` if exists. Validate credentials against provider API — throw `InvalidRepoCredentialsException` if rejected. Generate `webhookSecret = UUID.randomUUID().toString()` if not provided. Derive `webhookUrl` from app base URL + `/webhooks/github` or `/webhooks/gitlab`. Save `ConnectedRepo` with status `SCANNING` if `autoAnalyze=true`, else `CONNECTED`. Publish `RepoConnectedEvent`. Return `ConnectRepoResponse` including `webhookSecret` (only time it is ever returned). |
| `listRepos(UUID callerId)` | Load caller's orgId. Return `List<ConnectedRepoSummaryResponse>` for all repos in that org where status != DISCONNECTED. |
| `getRepo(UUID repoId, UUID callerId)` | Find repo — throw `ConnectedRepoNotFoundException` if not found. Assert caller is org member. Return `ConnectedRepoDetailResponse`. |
| `updateRepo(UUID repoId, UUID callerId, UpdateConnectedRepoRequest req)` | Assert caller is ADMIN. Apply only non-null fields (PATCH). Save. Return updated `ConnectedRepoDetailResponse`. |
| `disconnectRepo(UUID repoId, UUID callerId, DisconnectRepoRequest req)` | Assert caller is ADMIN. Throw `RepoAlreadyDisconnectedException` if already `DISCONNECTED`. Set `status = DISCONNECTED`. If `req.deleteAnalysisHistory = true`, delete all `PullRequest` records for this repo. Save. Publish `RepoDisconnectedEvent`. // ⚠️ REVIEW LATER: remove_webhook and archive_analysis_history async side effects not yet implemented |
| `reconnectRepo(UUID repoId, UUID callerId, ReconnectRepoRequest req)` | Assert caller is ADMIN. Throw `RepoNotConnectedException` if status != DISCONNECTED. If `req.accessToken` provided, update it. Set `status = CONNECTED`. Publish `RepoReconnectedEvent`. // ⚠️ REVIEW LATER: reinstall_webhook async side effect not yet implemented |
| `refreshWebhook(UUID repoId, UUID callerId)` | Assert caller is ADMIN. Generate new `webhookSecret`. Update entity. Publish `WebhookRefreshedEvent`. // ⚠️ REVIEW LATER: remove_old_webhook and install_new_webhook async side effects not yet implemented. Return `WebhookRefreshResponse`. |
| `testConnection(UUID repoId, UUID callerId)` | Assert caller is ADMIN. Make a test API call to the provider using stored `accessToken`. Return `RepoConnectionTestResponse`. // ⚠️ REVIEW LATER: actual HTTP call to provider (GitHub/GitLab API) not yet implemented — return a placeholder response with credentialsValid=false and a review comment |

### `service/PullRequestService.java`

| Method | Description |
|--------|-------------|
| `listPullRequests(UUID repoId, UUID callerId, PRListParams params)` | Assert caller is org member of the repo's org. Apply optional filters (status, analysisStatus, hasBreakingChanges, severity, author, dateFrom, dateTo, sortBy, sortOrder) in service layer using Java streams or JPQL. Return `List<PullRequestSummaryResponse>`. |
| `getPullRequest(UUID prId, UUID callerId)` | Find PR — throw `PullRequestNotFoundException` if not found. Assert caller is org member. Return `PullRequestDetailResponse` including breakingChanges, dependencyImpact, llmAnalysis. |
| `analyzePullRequest(UUID prId, UUID callerId, AnalyzePRRequest req)` | Find PR. If `analysisStatus = IN_PROGRESS` and `forceReanalyze = false`, throw `AnalysisAlreadyInProgressException`. Set `analysisStatus = PENDING`, generate new `analysisJobId = UUID.randomUUID()`. Save. Publish `PRAnalysisQueuedEvent`. // ⚠️ REVIEW LATER: actual queue_pr_analysis_job not yet implemented — job is published as an event only. Return `AnalyzeQueuedResponse` with 202. |
| `getAnalysisStatus(UUID prId, UUID callerId)` | Find PR. Assert org membership. Return `AnalysisStatusResponse`. Progress calculation: PENDING=0, IN_PROGRESS=50 (placeholder), COMPLETED=100, FAILED=0. // ⚠️ REVIEW LATER: real-time progress tracking not yet implemented |
| `approvePullRequest(UUID prId, UUID callerId, ApprovePRRequest req)` | Assert caller is ADMIN. Find PR. If PR has breaking changes and `req.acknowledgeBreakingChanges != true`, throw `BreakingChangeAcknowledgmentRequiredException`. Set `approvedBy`, `approvedAt`, `approvalComment`. Save. Publish `PRApprovedEvent`. // ⚠️ REVIEW LATER: post_github_comment, update_pr_status, send_approval_notification not yet implemented. Return `PRApprovalResponse`. |
| `blockPullRequest(UUID prId, UUID callerId, BlockPRRequest req)` | Assert caller is ADMIN. Find PR. Set `blockedBy`, `blockedAt`, `blockReason`. Save. Publish `PRBlockedEvent`. // ⚠️ REVIEW LATER: post_github_comment and update_pr_status not yet implemented. |
| `addComment(UUID prId, UUID callerId, AddPRCommentRequest req)` | Find PR. Assert org membership. Save `PRComment`. Publish `PRCommentAddedEvent`. // ⚠️ REVIEW LATER: notify_mentioned_users not yet implemented. Return `PRCommentResponse`. |
| `listComments(UUID prId, UUID callerId)` | Find PR. Assert org membership. Return `List<PRCommentResponse>` ordered by `createdAt ASC`. |

### `service/WebhookService.java`

| Method | Description |
|--------|-------------|
| `handleGitHubWebhook(String eventType, String signatureHeader, String rawBody)` | Validate HMAC-SHA256 signature using stored `webhookSecret` for the repo. Throw `InvalidWebhookSignatureException` if invalid. Parse event type from `X-GitHub-Event` header. Handle `pull_request` events (opened, synchronize, closed, merged). For other event types, return 400. Create or update `PullRequest` record. Publish `WebhookReceivedEvent`. // ⚠️ REVIEW LATER: queue_pr_analysis async side effect not yet implemented |
| `handleGitLabWebhook(String eventType, String tokenHeader, String rawBody)` | Validate `X-Gitlab-Token` header against stored `webhookSecret`. Parse GitLab merge request events. Create or update `PullRequest`. Publish `WebhookReceivedEvent`. // ⚠️ REVIEW LATER: queue_pr_analysis async side effect not yet implemented |
| `validateGitHubSignature(String payload, String signatureHeader, String secret)` → `boolean` | Compute `HMAC-SHA256(secret, payload)`. Compare with `signatureHeader` (format: `sha256=<hex>`). Use constant-time comparison to prevent timing attacks via `MessageDigest.isEqual`. |
| `validateGitLabToken(String tokenHeader, String secret)` → `boolean` | Simple string equality check — `tokenHeader.equals(secret)`. |

---

## Section 7: Controllers

All controllers annotated `@RestController`, `@Validated`. Identity from `authenticatedUserContextService.getCurrentUserId()`.

### `controller/ConnectedRepoController.java`

| Method | HTTP | Path | Calls | Returns |
|--------|------|------|-------|---------|
| `connectRepo` | POST | `/repositories` | `connectedRepoService.connectRepo(...)` | `201 ConnectRepoResponse` |
| `listRepositories` | GET | `/repositories` | `connectedRepoService.listRepos(...)` | `200 List<ConnectedRepoSummaryResponse>` |
| `getRepositoryById` | GET | `/repositories/{repositoryId}` | `connectedRepoService.getRepo(...)` | `200 ConnectedRepoDetailResponse` |
| `updateRepository` | PATCH | `/repositories/{repositoryId}` | `connectedRepoService.updateRepo(...)` | `200 ConnectedRepoDetailResponse` |
| `disconnectRepository` | POST | `/repositories/{repositoryId}/disconnect` | `connectedRepoService.disconnectRepo(...)` | `200 MessageResponse` |
| `reconnectRepository` | POST | `/repositories/{repositoryId}/reconnect` | `connectedRepoService.reconnectRepo(...)` | `200 ConnectedRepoDetailResponse` |
| `refreshWebhook` | POST | `/repositories/{repositoryId}/webhook/refresh` | `connectedRepoService.refreshWebhook(...)` | `200 WebhookRefreshResponse` |
| `testConnection` | POST | `/repositories/{repositoryId}/test` | `connectedRepoService.testConnection(...)` | `200 RepoConnectionTestResponse` |

### `controller/PullRequestController.java`

| Method | HTTP | Path | Calls | Returns |
|--------|------|------|-------|---------|
| `listPullRequests` | GET | `/repositories/{repositoryId}/pull-requests` | `pullRequestService.listPullRequests(...)` | `200 List<PullRequestSummaryResponse>` |
| `getPullRequestById` | GET | `/pull-requests/{prId}` | `pullRequestService.getPullRequest(...)` | `200 PullRequestDetailResponse` |
| `analyzePullRequest` | POST | `/pull-requests/{prId}/analyze` | `pullRequestService.analyzePullRequest(...)` | `202 AnalyzeQueuedResponse` |
| `getAnalysisStatus` | GET | `/pull-requests/{prId}/analysis/status` | `pullRequestService.getAnalysisStatus(...)` | `200 AnalysisStatusResponse` |
| `approvePullRequest` | POST | `/pull-requests/{prId}/approve` | `pullRequestService.approvePullRequest(...)` | `200 PRApprovalResponse` |
| `blockPullRequest` | POST | `/pull-requests/{prId}/block` | `pullRequestService.blockPullRequest(...)` | `200 MessageResponse` |
| `addPRComment` | POST | `/pull-requests/{prId}/comments` | `pullRequestService.addComment(...)` | `201 PRCommentResponse` |
| `listPRComments` | GET | `/pull-requests/{prId}/comments` | `pullRequestService.listComments(...)` | `200 List<PRCommentResponse>` |

### `controller/WebhookController.java`
- Base path: none (flat paths)
- Both endpoints: `requiresAuth = false` — must be explicitly permitted in `SecurityConfiguration`

| Method | HTTP | Path | Calls | Returns |
|--------|------|------|-------|---------|
| `handleGitHubWebhook` | POST | `/webhooks/github` | `webhookService.handleGitHubWebhook(...)` | `200 MessageResponse` |
| `handleGitLabWebhook` | POST | `/webhooks/gitlab` | `webhookService.handleGitLabWebhook(...)` | `200 MessageResponse` |

For webhook controllers, read raw body as `String` using `@RequestBody String rawBody` to allow HMAC computation before Jackson parsing. Read headers via `@RequestHeader`.

---

## Section 8: Query Param Holder

### `model/dto/request/PRListParams.java`
Used in `listPullRequests` — bound via `@ModelAttribute`:
```
status             PRStatus      nullable
analysisStatus     AnalysisStatus  nullable
hasBreakingChanges Boolean       nullable
severity           Severity      nullable
author             String        nullable
dateFrom           Instant       nullable
dateTo             Instant       nullable
sortBy             String        nullable  (createdAt|updatedAt|prNumber)
sortOrder          String        nullable  (asc|desc, default desc)
```

---

## Section 9: Constants

### `constant/RepoConstants.java`
Add if not already present (may exist from org/project module — only add missing values):
```java
DEFAULT_BRANCH = "main"
WEBHOOK_BASE_PATH_GITHUB = "/webhooks/github"
WEBHOOK_BASE_PATH_GITLAB = "/webhooks/gitlab"
only github and gitlab, no others
// ⚠️ REVIEW LATER: BASE_URL for webhook URL construction — read from application.yml once env config is finalized
```

### `constant/PRConstants.java`
```java
MAX_COMMENT_LENGTH = 5000
ANALYSIS_ESTIMATED_MINUTES = 5   // placeholder for estimated completion
```

---

## Section 10: Events

All events are plain POJOs published via `ApplicationEventPublisher`. No listeners yet — every `publishEvent(...)` call must have `// ⚠️ REVIEW LATER: [effect name] not yet implemented`.

| File | Fields |
|------|--------|
| `RepoConnectedEvent.java` | `repoId`, `orgId`, `connectedBy`, `provider` |
| `RepoDisconnectedEvent.java` | `repoId`, `orgId`, `disconnectedBy` |
| `RepoReconnectedEvent.java` | `repoId`, `orgId`, `reconnectedBy` |
| `WebhookRefreshedEvent.java` | `repoId`, `orgId`, `refreshedBy` |
| `PRAnalysisQueuedEvent.java` | `prId`, `repoId`, `analysisJobId`, `forceReanalyze` |
| `PRApprovedEvent.java` | `prId`, `repoId`, `approvedBy` |
| `PRBlockedEvent.java` | `prId`, `repoId`, `blockedBy`, `reason` |
| `PRCommentAddedEvent.java` | `commentId`, `prId`, `authorId`, `mentions` |
| `WebhookReceivedEvent.java` | `provider`, `eventType`, `repoId`, `prNumber` |

---

## Section 11: Security Configuration Update

Add the following to the existing `SecurityConfiguration.java` `authorizeHttpRequests` block — do NOT recreate the file:

```java
.requestMatchers(HttpMethod.POST, "/webhooks/github").permitAll()
.requestMatchers(HttpMethod.POST, "/webhooks/gitlab").permitAll()
```

These two endpoints must be accessible without a JWT token because they are called by GitHub/GitLab servers, not by human users. Authentication for these endpoints is done via HMAC signature validation inside `WebhookService`.

---

## Section 12: application.yml Additions

Add to the existing `application.yml` and `application-test.yml`:

```yaml
autoint:
  webhook:
    base-url: http://localhost:8080   # ⚠️ REVIEW LATER: set to real public URL in production
```

Create a `@Value("${autoint.webhook.base-url}")` field in `ConnectedRepoService` to construct `webhookUrl` dynamically.

---

## Section 13: Summary of All ⚠️ REVIEW LATER Comments in Code

Every item below must have a matching comment at the relevant line:

| Location | Topic |
|----------|-------|
| `ConnectedRepo.accessToken` | Encryption at rest not yet implemented |
| `ConnectedRepo.projectId` | Link to Project entity not finalized |
| `ConnectedRepo.notificationChannels` | Notification channel model not yet defined |
| `ConnectedRepoDetailResponse.dependencyCount` | Dependency scanning not implemented — return 0 |
| `ConnectedRepoDetailResponse.apiEndpointCount` | API endpoint scanning not implemented — return 0 |
| `ConnectedRepoService.connectRepo` `publishEvent` | webhook_installation, initial_dependency_scan, send_repo_connected_notification not implemented |
| `ConnectedRepoService.disconnectRepo` `publishEvent` | remove_webhook, archive_analysis_history not implemented |
| `ConnectedRepoService.reconnectRepo` `publishEvent` | reinstall_webhook not implemented |
| `ConnectedRepoService.refreshWebhook` `publishEvent` | remove_old_webhook, install_new_webhook not implemented |
| `ConnectedRepoService.testConnection` | Actual HTTP call to provider not implemented — returns placeholder |
| `PullRequestService.analyzePullRequest` `publishEvent` | queue_pr_analysis_job not implemented |
| `PullRequestService.getAnalysisStatus` | Real-time progress tracking not implemented |
| `PullRequestService.approvePullRequest` `publishEvent` | post_github_comment, update_pr_status, send_approval_notification not implemented |
| `PullRequestService.blockPullRequest` `publishEvent` | post_github_comment, update_pr_status not implemented |
| `PullRequestService.addComment` `publishEvent` | notify_mentioned_users not implemented |
| `WebhookService.handleGitHubWebhook` `publishEvent` | queue_pr_analysis not implemented |
| `WebhookService.handleGitLabWebhook` `publishEvent` | queue_pr_analysis not implemented |
| `AnalyzeQueuedResponse.estimatedCompletionTime` | Estimation logic not implemented — uses fixed 5-minute placeholder |
| `DependencyImpactResponse.criticalServices` | Sourced from dependency mapper — returns empty list for now |
| `application.yml autoint.webhook.base-url` | Must be set to real public URL in production |
| `RepoConstants.BASE_URL` | Read from application.yml once env config finalized |
