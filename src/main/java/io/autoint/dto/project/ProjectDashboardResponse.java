package io.autoint.dto.project;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ProjectDashboardResponse {
    private Summary summary;
    private DependencyRun dependencyRun;
    private List<TrendPoint> trend;
    private List<ImpactedService> impactedServices;
    private List<RecentPrScan> recentPrScans;
    private List<String> warnings;

    @Getter
    @Builder
    public static class Summary {
        private int totalRepos;
        private int totalServices;
        private int endpointsCount;
        private int endpointCallsCount;
        private int openPrs;
        private int breakingChanges;
        private int affectedServices;
    }

    @Getter
    @Builder
    public static class DependencyRun {
        private UUID analysisRunId;
        private String status;
        private Integer progressPercentage;
        private Integer repoCount;
        private Instant startedAt;
        private Instant completedAt;
        private Instant createdAt;
        private String errorMessage;
    }

    @Getter
    @Builder
    public static class TrendPoint {
        private String day;
        private int scans;
        private int breakingChanges;
    }

    @Getter
    @Builder
    public static class ImpactedService {
        private String serviceId;
        private String name;
        private String repoName;
        private int breakingChanges;
        private int openPrs;
        private String status;
    }

    @Getter
    @Builder
    public static class RecentPrScan {
        private UUID analysisRunId;
        private UUID prId;
        private String prNumber;
        private String title;
        private String repositoryName;
        private String repositoryFullName;
        private String author;
        private String status;
        private int breakingChanges;
        private Instant createdAt;
        private Instant completedAt;
    }
}
