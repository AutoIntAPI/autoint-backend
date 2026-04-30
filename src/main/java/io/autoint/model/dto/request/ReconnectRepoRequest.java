package io.autoint.model.dto.request;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ReconnectRepoRequest {

    // nullable — only provide if credentials changed
    private String accessToken;
}
