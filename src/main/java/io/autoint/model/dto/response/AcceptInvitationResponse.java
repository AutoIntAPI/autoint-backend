package io.autoint.model.dto.response;

import java.util.UUID;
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
public class AcceptInvitationResponse {

    private UUID userId;
    private String accessToken;
    private String refreshToken;
    // ⚠️ REVIEW LATER: token generation — coordinate with auth module
}
