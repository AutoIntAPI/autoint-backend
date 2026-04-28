package io.autoint.model.dto.request;

import io.autoint.enums.OrgMemberStatus;
import io.autoint.enums.OrgRole;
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
public class MemberListParams {

    private OrgRole role;
    private OrgMemberStatus status;
}