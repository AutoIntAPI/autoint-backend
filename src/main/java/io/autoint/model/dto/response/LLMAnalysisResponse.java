package io.autoint.model.dto.response;

import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class LLMAnalysisResponse {

    private String summary;
    private Double confidence;
    private List<String> suggestedActions;
}
