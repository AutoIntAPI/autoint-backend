package io.autoint.dto.pullrequest;

import java.util.List;
import java.util.UUID;

public record FixTargetResponse(String serviceId, String serviceName, UUID repositoryId,
        String repositoryName, List<String> affectedFiles) {}
