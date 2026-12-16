package com.leaguenex.common.search;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.search.SearchDtos.SearchResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/search")
@Tag(name = "Search", description = "Unified scoped search across athletes, clubs, teams, and leagues")
public class SearchController {

    private final SearchService searchService;

    public SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping
    @Operation(
            summary = "Unified entity search",
            description = "Searches athletes, clubs, teams, and leagues using parameterized SQL with per-type RBAC and organization-level scope isolation"
    )
    public ApiResponse<SearchResponse> search(
            Authentication auth,
            @RequestParam String q,
            @RequestParam(required = false) String types,
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "name") String sort
    ) {
        return ApiResponse.ok(searchService.search(auth, q, types, organizationId, page, size, sort));
    }
}
