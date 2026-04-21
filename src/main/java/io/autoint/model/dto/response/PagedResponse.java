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
public class PagedResponse<T> {

    private List<T> data;
    private Pagination pagination;

    public static <T> PagedResponse<T> of(List<T> data, long total, int page, int pageSize, int totalPages) {
        return PagedResponse.<T>builder()
            .data(data)
            .pagination(Pagination.builder()
                .total(total)
                .page(page)
                .pageSize(pageSize)
                .totalPages(totalPages)
                .build())
            .build();
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Pagination {
        private long total;
        private int page;
        private int pageSize;
        private int totalPages;
    }
}
