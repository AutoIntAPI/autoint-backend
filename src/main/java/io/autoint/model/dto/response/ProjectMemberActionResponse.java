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
public class ProjectMemberActionResponse {

    private UUID memberId;
    private UUID projectId;
    private UUID userId;
    private String email;
    private String projectRole;
    private String status;
}