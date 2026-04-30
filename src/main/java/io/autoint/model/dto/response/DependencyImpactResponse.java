package io.autoint.model.dto.response;

import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class DependencyImpactResponse {

    private int totalAffectedServices;
    // ⚠️ REVIEW LATER: criticalServices sourced from dependency mapper — returns empty list for now
    private List<String> criticalServices;
    private String estimatedBlastRadius;
}
