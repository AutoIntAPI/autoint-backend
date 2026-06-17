package io.autoint.model.dto.request;

import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;

import io.autoint.constant.ProjectConstants;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
}
