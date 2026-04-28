package io.autoint.model.dto.request;

import io.autoint.constant.OrgConstants;
import jakarta.validation.constraints.NotBlank;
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
public class CreateOrganizationRequest {

    @NotBlank
    @Size(min = OrgConstants.MIN_NAME_LENGTH, max = OrgConstants.MAX_NAME_LENGTH)
    private String name;


    @Size(max = OrgConstants.MAX_DESCRIPTION_LENGTH)
    private String description;
}