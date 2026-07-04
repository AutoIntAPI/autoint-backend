package io.autoint.dto.pullrequest;

import java.util.List;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class DependencyImpactResponse {

    private int totalAffectedServices;
    private List<String> criticalServices;
    private String estimatedBlastRadius;
}
