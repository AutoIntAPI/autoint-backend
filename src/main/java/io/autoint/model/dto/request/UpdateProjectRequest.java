package io.autoint.model.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.autoint.constant.ProjectConstants;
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
}
