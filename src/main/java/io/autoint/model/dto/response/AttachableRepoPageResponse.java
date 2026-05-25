package io.autoint.model.dto.response;

import java.util.List;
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
public class AttachableRepoPageResponse {

    private List<AttachableRepoResponse> items;
    private int page;
    private int size;
    private long total;
}
