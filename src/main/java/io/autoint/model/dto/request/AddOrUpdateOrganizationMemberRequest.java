package io.autoint.model.dto.request;

import java.util.UUID;

import io.autoint.enums.OrganizationMemberRole;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;

@Getter
public class AddOrUpdateOrganizationMemberRequest {

    @NotNull
    private UUID userId;

    @NotNull
    private OrganizationMemberRole role;
}
