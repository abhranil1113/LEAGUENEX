package com.leaguenex.common.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class PaginationUtilsAndPageResponseTest {

    @Test
    void pageResponseHandlesEmptyListAndBoundaries() {
        PageResponse<String> empty = PageResponse.of(List.of(), 0, 20);
        assertThat(empty.content()).isEmpty();
        assertThat(empty.totalElements()).isZero();
        assertThat(empty.totalPages()).isZero();
        assertThat(empty.first()).isTrue();
        assertThat(empty.last()).isTrue();
        assertThat(empty.hasNext()).isFalse();
        assertThat(empty.hasPrevious()).isFalse();

        PageResponse<String> page0 = PageResponse.of(List.of("a", "b", "c"), 0, 2);
        assertThat(page0.content()).containsExactly("a", "b");
        assertThat(page0.totalPages()).isEqualTo(2);
        assertThat(page0.first()).isTrue();
        assertThat(page0.last()).isFalse();
        assertThat(page0.hasNext()).isTrue();
        assertThat(page0.hasPrevious()).isFalse();
    }

    @Test
    void paginationUtilsClampsInvalidInputsAndWhitelistsSortField() {
        Pageable p = PaginationUtils.toPageable(-5, 500, "malicious; DROP TABLE", "asc", Set.of("createdAt", "name"), "createdAt");
        assertThat(p.getPageNumber()).isEqualTo(0);
        assertThat(p.getPageSize()).isEqualTo(100);
        Sort.Order order = p.getSort().getOrderFor("createdAt");
        assertThat(order).isNotNull();
        assertThat(order.getDirection()).isEqualTo(Sort.Direction.ASC);
    }
}
