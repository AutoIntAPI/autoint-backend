package io.autoint.service.pullrequest.workflow;

import com.fasterxml.jackson.databind.JsonNode;
import io.autoint.entity.PullRequestAnalysisRun;
import io.autoint.enums.*;
import io.autoint.exception.BadRequestException;
import io.autoint.repository.pullrequest.PullRequestAnalysisRunRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnalysisResultService {
    private final PullRequestAnalysisRunRepository runRepository;

    @Transactional
    public void apply(UUID runId, String taskId, String status, JsonNode report, JsonNode error) {
        PullRequestAnalysisRun run = runRepository.findById(runId).orElse(null);
        if (run == null) {
            log.info("Ignoring analysis result for unknown run. runId={}, taskId={}, status={}", runId, taskId, status);
            return;
        }
        if (run.getStatus() == AnalysisStatus.COMPLETED || run.getStatus() == AnalysisStatus.FAILED) {
            log.info("Ignoring duplicate terminal analysis result. runId={}, taskId={}, status={}, currentStatus={}",
                    runId, taskId, status, run.getStatus());
            return;
        }
        if (run.getGatewayTaskId() == null || taskId == null || !run.getGatewayTaskId().equals(taskId)) {
            throw new BadRequestException("Callback task id does not match analysis run: " + runId);
        }
        log.info("Applying analysis result. runId={}, prId={}, taskId={}, status={}",
                runId, run.getPullRequest().getId(), taskId, status);
        if (!"COMPLETED".equalsIgnoreCase(status)) {
            run.setStatus(AnalysisStatus.FAILED);
            run.setErrorCode(text(error, "code", "ANALYSIS_FAILED"));
            run.setErrorMessage(text(error, "message", "Analysis failed."));
            finish(run, AnalysisStatus.FAILED);
            log.info("Analysis finished with failure. runId={}, prId={}, taskId={}, errorCode={}",
                    runId, run.getPullRequest().getId(), taskId, run.getErrorCode());
            return;
        }
        run.setSummary(nullableText(report, "summary"));
        if (report != null && report.path("confidence").isNumber()) run.setConfidence(report.path("confidence").asDouble());
        run.setSuggestedActions(strings(report == null ? null : report.path("suggested_actions")));
        run.setGatewayPrId(nullableText(report, "gateway_pr_id"));
        JsonNode changes = report == null ? null : report.path("endpoint_changes");
        Set<String> affectedServices = new LinkedHashSet<>();
        Severity blastRadius = null;
        if (changes != null && changes.isArray()) {
            for (JsonNode change : changes) {
                boolean major = "major".equalsIgnoreCase(change.path("change_degree").asText());
                String serviceName = change.path("service_name").asText("unknown");
                affectedServices.add(serviceName);
                if (major) blastRadius = Severity.HIGH;
                else if (blastRadius == null) blastRadius = Severity.LOW;
            }
        }
        if (report != null && report.path("total_affected_services").canConvertToInt()) {
            run.setTotalAffectedServices(report.path("total_affected_services").asInt());
        } else {
            run.setTotalAffectedServices(affectedServices.size());
        }
        if (report != null && !report.path("blast_radius").isMissingNode() && !report.path("blast_radius").isNull()) {
            run.setEstimatedBlastRadius(parseSeverity(report.path("blast_radius").asText()));
        } else {
            run.setEstimatedBlastRadius(blastRadius);
        }
        finish(run, AnalysisStatus.COMPLETED);
        log.info("Analysis completed successfully. runId={}, prId={}, taskId={}, breakingChangeCount={}, affectedServiceCount={}",
                runId, run.getPullRequest().getId(), taskId,
                changes != null && changes.isArray() ? changes.size() : 0, affectedServices.size());
    }

    private void finish(PullRequestAnalysisRun run, AnalysisStatus status) {
        Instant now = Instant.now();
        run.setStatus(status); run.setCompletedAt(now); run.setNextPollAt(null);
        if (run.isCurrent()) {
            var pr = run.getPullRequest();
            pr.setAnalysisStatus(status); pr.setAnalysisCompletedAt(now);
            pr.setLlmSummary(run.getSummary()); pr.setLlmConfidence(run.getConfidence());
            pr.setLlmSuggestedActions(run.getSuggestedActions());
            pr.setTotalAffectedServices(run.getTotalAffectedServices());
            pr.setEstimatedBlastRadius(run.getEstimatedBlastRadius());
        }
    }

    private static String text(JsonNode node, String field, String fallback) {
        String value = nullableText(node, field); return value == null ? fallback : value;
    }
    private static String nullableText(JsonNode node, String field) {
        if (node == null || node.path(field).isMissingNode() || node.path(field).isNull()) return null;
        return node.path(field).asText();
    }
    private static List<String> strings(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node != null && node.isArray()) node.forEach(value -> values.add(value.asText()));
        return values;
    }

    private static Severity parseSeverity(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Severity.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
