package io.autoint.dto.pullrequest;

import com.fasterxml.jackson.databind.JsonNode;
import io.autoint.service.gateway.GatewayDiffAnalysisClient.ApiChangeRecord;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter @Builder
public class AnalysisReportResponse {
    private UUID id;
    private String status;
    private String engineStatus;
    private JsonNode rawReport;
    private JsonNode engineError;
    private boolean isBreaking;
    private String summary;
    private Double confidence;
    private List<String> suggestedActions;
    private UUID prId;
    private String prNumber;
    private String prTitle;
    private String repositoryName;
    private String repositoryFullName;
    private List<ApiChangeRecord> breakingChanges;
    private Instant startedAt;
    private Instant completedAt;
    private Instant createdAt;
}
