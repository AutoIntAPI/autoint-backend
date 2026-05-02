package io.autoint.model.dto.response;

import java.time.Instant;
import java.util.UUID;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ConnectRepoResponse {

    private UUID repositoryId;
    private String name;
    private String provider;
    private String webhookUrl;
    // webhookSecret is only returned once, at connect time
    private String webhookSecret;
    private String status;
    private Instant createdAt;
}
