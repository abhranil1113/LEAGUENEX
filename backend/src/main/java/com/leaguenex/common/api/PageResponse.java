package com.leaguenex.common.api;

import java.util.List;
import org.springframework.data.domain.Page;

public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last,
        boolean hasNext,
        boolean hasPrevious
) {
    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast(),
                page.hasNext(),
                page.hasPrevious()
        );
    }

    public static <T> PageResponse<T> of(List<T> allItems, int page, int size) {
        int safePage = PaginationUtils.safePage(page);
        int safeSize = PaginationUtils.safeSize(size);
        int total = allItems == null ? 0 : allItems.size();
        long fromLong = (long) safePage * safeSize;
        int fromIndex = (int) Math.min(fromLong, total);
        int toIndex = (int) Math.min(fromLong + safeSize, total);
        List<T> slice = total == 0 ? List.of() : allItems.subList(fromIndex, toIndex);
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        boolean first = safePage == 0;
        boolean last = totalPages == 0 || safePage >= totalPages - 1;
        boolean hasNext = !last && totalPages > 0;
        boolean hasPrevious = safePage > 0 && totalPages > 0;
        return new PageResponse<>(slice, safePage, safeSize, total, totalPages, first, last, hasNext, hasPrevious);
    }
}
