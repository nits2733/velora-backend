package com.velora.backend.controller.admin;

import com.velora.backend.dto.review.AdminReviewFilter;
import com.velora.backend.dto.review.AdminReviewResponse;
import com.velora.backend.dto.review.AdminReviewSummaryResponse;
import com.velora.backend.service.review.AdminReviewService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/reviews")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin reviews", description = "Every customer review across the platform, for operations staff (read-only)")
public class AdminReviewController {

    private static final int MAX_PAGE_SIZE = 50;

    private final AdminReviewService adminReviewService;

    @GetMapping
    @Operation(summary = "Paged list of every review with the professional, customer and booking reference (admin only). "
            + "rating = exact stars, maxRating = that many stars or fewer (3 = low-rated). from/to are inclusive review "
            + "dates in zone (default UTC). search matches the comment, either name, or 'GRV-2028' / a bare booking id")
    public ResponseEntity<PageResponse<AdminReviewResponse>> list(
            @RequestParam(required = false) Integer rating,
            @RequestParam(required = false) Integer maxRating,
            @RequestParam(required = false) Long professionalId,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) String search,
            @Parameter(description = "createdAt (default) or rating")
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AdminReviewFilter filter = new AdminReviewFilter(rating, maxRating, professionalId, customerId, from, to, zone,
                search, sortBy, "asc".equalsIgnoreCase(direction));
        return ResponseEntity.ok(adminReviewService.list(
                filter, Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE)));
    }

    @GetMapping("/summary")
    @Operation(summary = "Headline numbers: star distribution (5 to 1), total, average, low-rated (3 or fewer) count over "
            + "from..to (both or neither; all time without), plus the share of 4-5 star reviews over the last 30 days "
            + "and the average of this calendar month against the previous one (admin only)")
    public ResponseEntity<AdminReviewSummaryResponse> summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String zone) {
        return ResponseEntity.ok(adminReviewService.summary(from, to, zone));
    }
}
