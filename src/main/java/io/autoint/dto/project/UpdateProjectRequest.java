package io.autoint.dto.project;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.autoint.constant.ProjectConstants;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.DecimalMax;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateProjectRequest {

    @Size(min = ProjectConstants.MIN_NAME_LENGTH, max = ProjectConstants.MAX_NAME_LENGTH)
    private String name;

    @Size(max = ProjectConstants.MAX_DESCRIPTION_LENGTH)
    private String description;

    private Boolean active;

    @JsonProperty("isPublic")
    private Boolean isPublic;

    @Size(max = 5000)
    private String analysisInstructions;

    @Size(max = 100)
    private String preferredReviewStyle;

    private Boolean includeSecurityReview;
    @Min(0)
    private Integer maxFixRetries;
    @DecimalMin("0.0") @DecimalMax("1.0")
    private Double minFixConfidenceScore;
    private Boolean allowFallbackConfidence;
    @Min(1)
    private Integer maxFixAiCalls;
    private Boolean scoreFixConfidence;
    private Boolean semanticFixReviewEnabled;
    @DecimalMin("0.0") @DecimalMax("1.0")
    private Double semanticFixMinConfidence;
}
