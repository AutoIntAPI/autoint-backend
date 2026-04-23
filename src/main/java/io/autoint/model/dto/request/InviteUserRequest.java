package io.autoint.model.dto.request;

import io.autoint.enums.UserRoleName;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Set;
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
    @NotEmpty
    private Set<UserRoleName> roles;

    private String customMessage;
}
