package io.autoint.service.pullrequest.workflow;

import io.autoint.dto.pullrequest.*;
import io.autoint.entity.*;
import io.autoint.enums.*;
import io.autoint.exception.*;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.repository.project.ProjectRepository;
import io.autoint.repository.pullrequest.*;
import io.autoint.repository.user.UserRepository;
import io.autoint.service.gateway.*;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class PullRequestFixWorkflowService {
    private static final List<FixRunStatus> ACTIVE = List.of(
            FixRunStatus.PENDING, FixRunStatus.RUNNING, FixRunStatus.AWAITING_INPUT);
    private final WorkflowCapabilityService capabilityService;
    private final GatewayDependencyMapperClient dependencyClient;
    private final GatewayDiffAnalysisClient gatewayDiffClient;
    private final GatewayFixGenerationClient fixClient;
    private final PullRequestRepository pullRequestRepository;
    private final PullRequestAnalysisRunRepository analysisRunRepository;
    private final PullRequestFixRunRepository fixRunRepository;
    private final ProjectRepository projectRepository;
    private final ProjectRepoAttachmentRepository attachmentRepository;
    private final UserRepository userRepository;
    private final GitHubRepoTokenResolver tokenResolver;
    private final FixRunPersistenceService persistenceService;
    private final GatewayCallbackUrlFactory callbackUrlFactory;

    @Transactional(readOnly = true)
    public List<FixTargetResponse> targets(UUID projectId, UUID prId) {
        capabilityService.requireFix();
        requireActiveProject(projectId);
        PullRequest pr = requireProjectPullRequest(projectId, prId);
        PullRequestAnalysisRun analysis = analysisRunRepository
                .findFirstByProjectIdAndPullRequestIdAndCurrentTrueOrderByCreatedAtDesc(projectId, prId)
                .filter(run -> run.getStatus() == AnalysisStatus.COMPLETED)
                .orElseThrow(
                        () -> new ConflictException("A completed analysis is required before loading fix targets."));
        List<GatewayDiffAnalysisClient.ApiChangeRecord> apiChanges = gatewayDiffClient
                .getApiChangesByAnalysis(analysis.getId());
        if (apiChanges.isEmpty())
            return List.of();
        List<Repo> attachedRepos = attachmentRepository.findReposByProjectId(projectId);
        List<GatewayDependencyMapperClient.ServiceSummary> services = dependencyClient.listServices();
        GatewayDependencyMapperClient.ServiceSummary sourceService = services.stream()
                .filter(service -> matchingRepo(service, List.of(pr.getRepo())) != null)
                .findFirst().orElseThrow(() -> new UnprocessableException(
                        "The pull request repository was not resolved by the dependency mapper."));
        return services.stream()
                .filter(service -> dependencyClient.getDependencies(service.id()).stream()
                        .anyMatch(dependency -> sourceService.id().equals(dependency.dependsOnServiceId())))
                .map(service -> Map.entry(service, matchingRepo(service, attachedRepos)))
                .filter(entry -> entry.getValue() != null && !entry.getValue().getId().equals(pr.getRepo().getId()))
                .map(entry -> new FixTargetResponse(String.valueOf(entry.getKey().id()), entry.getKey().name(),
                        entry.getValue().getId(), entry.getValue().getFullName(), affectedFiles(entry.getKey().id())))
                .toList();
    }

    public FixRunResponse start(UUID projectId, UUID prId, UUID callerId, StartFixRequest request) {
        requireActiveProject(projectId);
        requirePullRequest(prId);
        PullRequestAnalysisRun analysis = analysisRunRepository
                .findFirstByProjectIdAndPullRequestIdAndCurrentTrueOrderByCreatedAtDesc(projectId, prId)
                .filter(run -> run.getStatus() == AnalysisStatus.COMPLETED)
                .orElseThrow(() -> new ConflictException("A completed analysis is required before generating a fix."));
        if (fixRunRepository.existsByAnalysisRunPullRequestIdAndDownstreamServiceIdAndStatusIn(
                prId, request.downstreamServiceId(), ACTIVE)) {
            throw new ConflictException("A fix is already active for this pull request and service.");
        }
        User user = userRepository.findById(callerId)
                .orElseThrow(() -> new NotFoundException("User not found: " + callerId));
        PullRequestFixRun run = persistenceService.save(PullRequestFixRun.builder()
                .analysisRun(analysis).requestedBy(user)
                .downstreamServiceId(request.downstreamServiceId()).build());
        return persistenceService.toResponse(run);
    }

    @Async
    public void dispatchStartAsync(UUID projectId, UUID prId, UUID runId) {
        try {
            capabilityService.requireFix();
            PullRequestFixRun run = fixRunRepository.findDetailedById(runId)
                    .filter(item -> item.getAnalysisRun().getPullRequest().getId().equals(prId))
                    .orElseThrow(() -> new NotFoundException("Fix run not found: " + runId));
            if (run.getStatus() == FixRunStatus.COMPLETED || run.getStatus() == FixRunStatus.FAILED
                    || run.getStatus() == FixRunStatus.CANCELLED) {
                return;
            }
            PullRequest pr = run.getAnalysisRun().getPullRequest();
            PullRequestAnalysisRun analysis = run.getAnalysisRun();
            Project project = projectRepository.findById(projectId)
                    .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
            FixTargetResponse target = targets(projectId, prId).stream()
                    .filter(item -> item.serviceId().equals(run.getDownstreamServiceId()))
                    .findFirst().orElseThrow(() -> new UnprocessableException(
                            "Selected service is not an affected project repository."));
            if (target.affectedFiles().isEmpty())
                throw new UnprocessableException("No affected files were resolved for this service.");
            Repo repo = attachmentRepository.findByProject_IdAndRepo_Id(projectId, target.repositoryId())
                    .map(ProjectRepoAttachment::getRepo)
                    .orElseThrow(() -> new NotFoundException("Target repository is not attached to this project."));
            String token = tokenResolver.resolveAccessToken(repo);
            List<GatewayDiffAnalysisClient.ApiChangeRecord> changes = gatewayDiffClient
                    .getApiChangesByAnalysis(analysis.getId());
            Map<String, Object> apiChanges = Map.of("changes", changes.stream().map(change -> Map.of(
                    "type", change.changeDegree() != null ? change.changeDegree().toUpperCase(Locale.ROOT) : "MINOR",
                    "endpoint", change.endpointUrl(),
                    "description", Objects.toString(change.description(), ""))).toList());
            String callbackUrl = callbackUrlFactory.fixRun(run.getId());
            var gatewayRequest = new GatewayFixGenerationClient.FixRunRequest(
                    projectId.toString(), analysis.getId().toString(), run.getId().toString(),
                    pr.getRepo().getFullName() + "#" + pr.getPrNumber(), callbackUrl, callbackUrl,
                    run.getDownstreamServiceId(), apiChanges,
                    List.of(), target.affectedFiles(), repo.getRepositoryUrl(), token, repo.getDefaultBranch(),
                    project.getMaxFixRetries(), project.getMinFixConfidenceScore(), project.isAllowFallbackConfidence(),
                    project.getMaxFixAiCalls(), project.isScoreFixConfidence(), true,
                    project.isSemanticFixReviewEnabled(), project.getSemanticFixMinConfidence());
            run.setTargetRepo(repo);
            run.setStatus(FixRunStatus.RUNNING);
            run.setStartedAt(Instant.now());
            persistenceService.save(run);
            persistenceService.apply(run.getId(), fixClient.start(gatewayRequest));
        } catch (RuntimeException ex) {
            persistenceService.fail(runId, "DISPATCH_FAILED", ex.getMessage());
            log.warn("Fix dispatch failed. runId={}, prId={}, reason={}", runId, prId, ex.getMessage(), ex);
        }
    }

    @Transactional
    public FixRunResponse resume(UUID projectId, UUID prId, UUID runId, ResumeFixRequest request) {
        log.info("Received fix review decision. runId={}, prId={}, decision={}", runId, prId, request.decision());
        requireActiveProject(projectId);
        requireProjectPullRequest(projectId, prId);
        PullRequestFixRun run = fixRunRepository.findByIdAndAnalysisRunPullRequestId(runId, prId)
                .orElseThrow(() -> new NotFoundException("Fix run not found: " + runId));
        if (run.getStatus() != FixRunStatus.AWAITING_INPUT) {
            run = syncAwaitingInputFromGateway(run);
        }
        if (run.getStatus() != FixRunStatus.AWAITING_INPUT)
            throw new ConflictException("Fix run is not awaiting review.");
        
        String normalizedDecision = normalize(request.decision());
        run.setReviewedAt(Instant.now());
        run.setStatus(FixRunStatus.RUNNING);
        persistenceService.save(run);
        log.info("Recorded fix review decision locally. runId={}, normalizedDecision={}", runId, normalizedDecision);
        
        // Dispatch to gateway asynchronously
        java.util.concurrent.CompletableFuture.runAsync(() -> 
            dispatchResumeAsync(runId, request.decision(), request.notes())
        );

        return persistenceService.toResponse(run);
    }

    @Async
    public void dispatchResumeAsync(UUID runId, String decisionValue, String notes) {
        try {
            log.info("Dispatching fix review resume async. runId={}, decision={}, hasNotes={}", runId, decisionValue,
                    notes != null && !notes.isBlank());
            PullRequestFixRun run = persistenceService.requireDetailed(runId);
            String decision = normalize(decisionValue);
            capabilityService.requireFix();
            Repo targetRepo = resolveResumeTargetRepo(run);
            String token = tokenResolver.resolveAccessToken(targetRepo);
            String gatewayFixId = run.getGatewayRunId() != null && !run.getGatewayRunId().isBlank()
                    ? run.getGatewayRunId()
                    : run.getId().toString();
            persistenceService.apply(runId,
                    fixClient.resume(gatewayFixId,
                            new GatewayFixGenerationClient.FixResumeRequest(decision, notes, token)));
            log.info("Successfully dispatched fix review resume to gateway. runId={}", runId);
        } catch (RuntimeException ex) {
            persistenceService.fail(runId, "RESUME_FAILED", ex.getMessage());
            log.warn("Fix resume dispatch failed. runId={}, reason={}", runId, ex.getMessage(), ex);
        }
    }

    private Repo resolveResumeTargetRepo(PullRequestFixRun run) {
        if (run.getTargetRepo() != null) {
            return run.getTargetRepo();
        }

        PullRequestAnalysisRun analysisRun = run.getAnalysisRun();
        UUID projectId = analysisRun.getProject().getId();
        PullRequest pullRequest = analysisRun.getPullRequest();
        UUID prId = pullRequest.getId();
        List<Repo> attachedRepos = attachmentRepository.findReposByProjectId(projectId);
        Repo repo = targets(projectId, prId).stream()
                .filter(item -> item.serviceId().equals(run.getDownstreamServiceId()))
                .findFirst()
                .flatMap(target -> attachedRepos.stream()
                        .filter(attachedRepo -> attachedRepo.getId().equals(target.repositoryId()))
                        .findFirst())
                .orElseGet(pullRequest::getRepo);
        if (repo == null) {
            throw new NotFoundException("Resume target repository could not be resolved for fix run: " + run.getId());
        }
        run.setTargetRepo(repo);
        persistenceService.save(run);
        return repo;
    }

    @Transactional(readOnly = true)
    public List<FixRunResponse> list(UUID projectId, UUID prId) {
        requireProjectPullRequest(projectId, prId);
        return fixRunRepository.findByAnalysisRunPullRequestIdOrderByCreatedAtDesc(prId).stream()
                .map(persistenceService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public FixRunResponse get(UUID projectId, UUID prId, UUID runId) {
        requireProjectPullRequest(projectId, prId);
        return fixRunRepository.findByIdAndAnalysisRunPullRequestId(runId, prId).map(persistenceService::toResponse)
                .orElseThrow(() -> new NotFoundException("Fix run not found: " + runId));
    }

    private PullRequest requirePullRequest(UUID id) {
        return pullRequestRepository.findDetailedById(id)
                .orElseThrow(() -> new NotFoundException("Pull request not found: " + id));
    }

    private PullRequest requireProjectPullRequest(UUID projectId, UUID prId) {
        PullRequest pr = requirePullRequest(prId);
        if (!attachmentRepository.existsByProject_IdAndRepo_Id(projectId, pr.getRepo().getId())) {
            throw new NotFoundException("Pull request does not belong to project: " + projectId);
        }
        return pr;
    }

    private void requireActiveProject(UUID projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("Project not found: " + projectId));
        if (!project.isActive()) {
            throw new ConflictException("Manual workflows are unavailable for archived projects.");
        }
    }

    private static String normalize(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "approve", "accept", "valid" -> "accept";
            case "retry", "request_changes" -> "retry";
            case "reject", "cancel", "abort" -> "cancel";
            default -> throw new BadRequestException("Unsupported fix decision: " + value);
        };
    }

    private PullRequestFixRun syncAwaitingInputFromGateway(PullRequestFixRun run) {
        String gatewayFixId = run.getGatewayRunId() != null && !run.getGatewayRunId().isBlank()
                ? run.getGatewayRunId()
                : run.getId().toString();
        try {
            GatewayFixGenerationClient.FixRunResponse gatewayResponse = fixClient.get(gatewayFixId);
            if (isAwaitingInput(gatewayResponse.status())) {
                log.info("Syncing fix run awaiting-input state from gateway before resume. runId={}, gatewayFixId={}",
                        run.getId(), gatewayFixId);
                return persistenceService.apply(run.getId(), gatewayResponse);
            }
            log.info("Fix run is not awaiting input locally or in gateway. runId={}, localStatus={}, gatewayStatus={}",
                    run.getId(), run.getStatus(), gatewayResponse.status());
        } catch (RuntimeException ex) {
            log.warn("Fix run gateway state sync before resume failed. runId={}, reason={}",
                    run.getId(), ex.getMessage());
        }
        return run;
    }

    private static boolean isAwaitingInput(String status) {
        return switch (status == null ? "" : status.toLowerCase(Locale.ROOT)) {
            case "awaiting_input", "paused", "interrupted" -> true;
            default -> false;
        };
    }

    private Repo matchingRepo(GatewayDependencyMapperClient.ServiceSummary service, List<Repo> repos) {
        return repos.stream().filter(repo -> Objects.equals(service.repositoryId(), repo.getId().toString())
                || sameRepository(service.repositoryUrl(), repo.getRepositoryUrl())
                || repo.getFullName().equalsIgnoreCase(Objects.toString(service.repositoryId(), "")))
                .findFirst().orElse(null);
    }

    private List<String> affectedFiles(String serviceId) {
        Set<String> files = new LinkedHashSet<>();
        for (GatewayDependencyMapperClient.ServiceApi api : dependencyClient.getApis(serviceId)) {
            for (GatewayDependencyMapperClient.ApiCall call : dependencyClient.getApiCalls(api.id())) {
                if (call.filePath() != null && !call.filePath().isBlank())
                    files.add(call.filePath().split(":")[0]);
            }
        }
        return List.copyOf(files);
    }

    private static boolean sameRepository(String left, String right) {
        if (left == null || right == null)
            return false;
        return left.replaceAll("[/.]git$", "").equalsIgnoreCase(right.replaceAll("[/.]git$", ""));
    }
}
