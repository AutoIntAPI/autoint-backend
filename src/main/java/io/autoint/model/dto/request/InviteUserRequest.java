package io.autoint.model.dto.request;

import io.autoint.enums.ProjectRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
public class InviteUserRequest {

    @NotBlank
    @Email
    private String email;

    @NotNull
    private ProjectRole projectRole;

    private String customMessage;
}
