package io.autoint.dto.project;

import java.util.List;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class DependencyGraphResponse {
    private UUID analysisRunId;
    private String status;
    private Integer progressPercentage;
    private Integer repoCount;
    private DependencyGraphSummaryResponse summary;
    private List<DependencyGraphNodeResponse> nodes;
    private List<DependencyGraphEdgeResponse> edges;

    @Getter
    @Builder
    public static class DependencyGraphSummaryResponse {
        private Integer totalServices;
        private Integer endpointsCount;
        private Integer endpointCallsCount;
    }

    @Getter
    @Builder
    public static class DependencyGraphNodeResponse {
        private String id;
        private String label;
        private String repoId;
        private String repoName;
        private Integer endpointsCount;
    }

    @Getter
    @Builder
    public static class DependencyGraphEdgeResponse {
        private String id;
        private String source;
        private String target;
    }
}
