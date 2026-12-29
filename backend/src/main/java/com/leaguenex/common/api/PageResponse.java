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
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(100, size));
        int total = allItems == null ? 0 : allItems.size();
        int fromIndex = Math.min(safePage * safeSize, total);
        int toIndex = Math.min(fromIndex + safeSize, total);
        List<T> slice = total == 0 ? List.of() : allItems.subList(fromIndex, toIndex);
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        boolean first = safePage == 0;
        boolean last = totalPages == 0 || safePage >= totalPages - 1;
        boolean hasNext = !last && totalPages > 0;
        boolean hasPrevious = safePage > 0 && totalPages > 0;
        return new PageResponse<>(slice, safePage, safeSize, total, totalPages, first, last, hasNext, hasPrevious);
    }
}
