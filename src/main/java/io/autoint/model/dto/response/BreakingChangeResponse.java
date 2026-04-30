package io.autoint.model.dto.response;

import java.util.List;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class BreakingChangeResponse {

    private UUID id;
    private String type;
    private String severity;
    private String apiEndpoint;
    private String description;
    private String recommendation;
    private List<String> affectedServices;
    private String diffSnippet;
}
