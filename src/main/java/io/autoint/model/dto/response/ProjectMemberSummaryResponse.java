package io.autoint.model.dto.response;

import java.time.Instant;
import java.util.List;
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
public class ProjectMemberSummaryResponse {

    private UUID userId;
    private String email;
    private String fullName;
    private String avatarUrl;
    private String projectRole;
    private String status;
    private Instant joinedAt;
    private List<String> permissions;
}