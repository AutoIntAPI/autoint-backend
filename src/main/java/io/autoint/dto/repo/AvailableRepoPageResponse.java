package io.autoint.dto.repo;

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
public class AvailableRepoPageResponse {

    private List<AvailableRepoResponse> items;
    private int page;
    private int size;
    private long total;
}
