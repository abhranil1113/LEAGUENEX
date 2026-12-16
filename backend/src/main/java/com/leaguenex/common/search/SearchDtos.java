package com.leaguenex.common.search;

import com.leaguenex.common.api.PageResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class SearchDtos {

    private SearchDtos() {}

    public record SearchResultItem(
            UUID id,
            String type,
            String name,
            String slug,
            String status,
            UUID organizationId,
            Instant createdAt
    ) {}

    public record SearchResponse(
            String query,
            List<String> types,
            PageResponse<SearchResultItem> results
    ) {}
}
