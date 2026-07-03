package io.autoint.dto.project;

import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;

import io.autoint.constant.ProjectConstants;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Size;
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
public class CreateProjectRequest {

    @NotBlank
    @Size(min = ProjectConstants.MIN_NAME_LENGTH, max = ProjectConstants.MAX_NAME_LENGTH)
    private String name;

    @NotNull(message = "Organization id is required")
    private UUID organizationId;


    @Size(max = ProjectConstants.MAX_DESCRIPTION_LENGTH)
    private String description;

    @Valid
    private List<ProjectMemberRequest> members;

    @Builder.Default
    @JsonProperty("isPublic")
    private Boolean isPublic = Boolean.FALSE;

    @Size(max = 5000)
    private String analysisInstructions;

    @Size(max = 100)
    private String preferredReviewStyle;

    @Builder.Default
    private Boolean includeSecurityReview = Boolean.TRUE;

    @Min(0)
    @Builder.Default private Integer maxFixRetries = 3;
    @DecimalMin("0.0") @DecimalMax("1.0")
    @Builder.Default private Double minFixConfidenceScore = 0.6;
    @Builder.Default private Boolean allowFallbackConfidence = Boolean.FALSE;
    @Min(1)
    @Builder.Default private Integer maxFixAiCalls = 3;
    @Builder.Default private Boolean scoreFixConfidence = Boolean.FALSE;
    @Builder.Default private Boolean semanticFixReviewEnabled = Boolean.FALSE;
    @DecimalMin("0.0") @DecimalMax("1.0")
    @Builder.Default private Double semanticFixMinConfidence = 0.7;
}
