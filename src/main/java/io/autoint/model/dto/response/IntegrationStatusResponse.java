package io.autoint.model.dto.response;

import io.autoint.enums.IntegrationType;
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
public class IntegrationStatusResponse {

    private IntegrationType type;
    private boolean enabled;
    private String detail; // e.g. masked webhook URL or user email
}
