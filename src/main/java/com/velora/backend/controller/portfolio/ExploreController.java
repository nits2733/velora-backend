package com.velora.backend.controller.portfolio;

import com.velora.backend.dto.portfolio.ExploreDesignDetailResponse;
import com.velora.backend.dto.portfolio.ExploreDesignResponse;
import com.velora.backend.dto.portfolio.ExploreSearchFilter;
import com.velora.backend.dto.portfolio.PortfolioStatsResponse.StyleCount;
import com.velora.backend.service.portfolio.ExploreService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

/**
 * Read-only designs for the customer app's Explore pages. Public (the app has a guest mode), so it exposes only
 * ACTIVE designs in visible categories and never anything about the professionals involved.
 */
@RestController
@RequestMapping("/api/explore")
@RequiredArgsConstructor
@Tag(name = "Explore", description = "Designs for customers to browse (public, read-only)")
public class ExploreController {

    private static final int MAX_PAGE_SIZE = 50;
    private static final CacheControl BRIEFLY = CacheControl.maxAge(Duration.ofMinutes(2)).cachePublic();

    private final ExploreService exploreService;

    @GetMapping("/designs")
    @Operation(summary = "Browse designs. category matches a category and its subcategories; style may be repeated "
            + "and matches ANY of them; search matches title, description or a style label. Sorted by the admin's "
            + "curated order then newest (sortBy=curated, default), or newest first (sortBy=newest)")
    public ResponseEntity<PageResponse<ExploreDesignResponse>> list(
            @RequestParam(required = false) Long category,
            @RequestParam(required = false) List<String> style,
            @RequestParam(required = false) String search,
            @Parameter(description = "curated (default) or newest")
            @RequestParam(defaultValue = "curated") String sortBy,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageResponse<ExploreDesignResponse> body = exploreService.list(
                new ExploreSearchFilter(category, style, search), sortBy,
                Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        return ResponseEntity.ok().cacheControl(BRIEFLY).body(body);
    }

    @GetMapping("/designs/{id}")
    @Operation(summary = "One design in full: the whole gallery, style labels and the project facts the admin filled in")
    public ResponseEntity<ExploreDesignDetailResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(BRIEFLY).body(exploreService.get(id));
    }

    @GetMapping("/styles")
    @Operation(summary = "Style labels in use on visible designs with how many designs carry each, most used first")
    public ResponseEntity<List<StyleCount>> styles() {
        return ResponseEntity.ok().cacheControl(BRIEFLY).body(exploreService.styles());
    }
}
