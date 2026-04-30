package io.autoint.model.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class BlockPRRequest {

    @NotBlank(message = "reason is required")
    private String reason;
}
