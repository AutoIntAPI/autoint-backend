package io.autoint.model.dto.request;

import io.autoint.constant.UserConstants;
import io.autoint.enums.UserStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
public class ListUsersParams {

    @Builder.Default
    @Min(0)
    private Integer page = 0;

    @Builder.Default
    @Min(1)
    @Max(UserConstants.MAX_PAGE_SIZE)
    private Integer pageSize = UserConstants.DEFAULT_PAGE_SIZE;

    private UserStatus status;
    private String search;
}
