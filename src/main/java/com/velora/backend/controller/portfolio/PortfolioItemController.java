package com.velora.backend.controller.portfolio;

import com.velora.backend.dto.portfolio.PortfolioItemResponse;
import com.velora.backend.dto.portfolio.PortfolioListItemResponse;
import com.velora.backend.dto.portfolio.PortfolioSearchFilter;
import com.velora.backend.dto.portfolio.PortfolioStatsResponse;
import com.velora.backend.dto.portfolio.SavePortfolioItemRequest;
import com.velora.backend.dto.portfolio.UpdatePortfolioStatusRequest;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.portfolio.PortfolioItemService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/portfolio")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Portfolio", description = "Professional work-sample catalog. Browse/search is admin-only "
        + "(assignment context); upload/edit/delete stays professional self-service on their own items")
public class PortfolioItemController {

    private static final int MAX_PAGE_SIZE = 50;

    private final PortfolioItemService portfolioItemService;

    @GetMapping
    @Operation(summary = "Browse the portfolio catalog with pagination and filters (admin only). Each row carries "
            + "everything a card needs: status, style tags, images, owner and booking-reference counts. "
            + "`style` may be repeated and matches an item with ANY of them; `search` matches title, description, "
            + "a style label, or a reference like PRT-108")
    public ResponseEntity<PageResponse<PortfolioListItemResponse>> search(
            @RequestParam(required = false) Long category,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) List<String> style,
            @RequestParam(required = false) Long professionalId,
            @RequestParam(required = false) PortfolioStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "createdAt (default), updatedAt, title, priceEstimate or mostReferenced")
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {

        PortfolioSearchFilter filter = new PortfolioSearchFilter(category, search, style, professionalId, status);
        return ResponseEntity.ok(portfolioItemService.search(filter, sortBy, "asc".equalsIgnoreCase(direction),
                Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE)));
    }

    @GetMapping("/stats")
    @Operation(summary = "Headline numbers and per-category / per-status counts for the portfolio screen (admin only)")
    public ResponseEntity<PortfolioStatsResponse> stats() {
        return ResponseEntity.ok(portfolioItemService.stats());
    }

    @GetMapping("/styles")
    @Operation(summary = "Every style label in use with its item count, most used first, then suggested labels "
            + "nobody uses yet with a count of 0 - for the style filter and the tag picker (admin only)")
    public ResponseEntity<List<PortfolioStatsResponse.StyleCount>> styles() {
        return ResponseEntity.ok(portfolioItemService.styles());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get portfolio item details by id (admin only)")
    public ResponseEntity<PortfolioItemResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(portfolioItemService.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('PROFESSIONAL', 'ADMIN')")
    @Operation(summary = "Upload a new portfolio item. A professional adds to their own portfolio; an admin adds on "
            + "a professional's behalf and may name one with the optional professionalId query parameter")
    public ResponseEntity<PortfolioItemResponse> create(@AuthenticationPrincipal UserPrincipal principal,
                                                          @RequestParam(required = false) Long professionalId,
                                                          @Valid @RequestBody SavePortfolioItemRequest request) {
        PortfolioItemResponse response = principal.getRole() == Role.ADMIN
                ? portfolioItemService.createAsAdmin(professionalId, request)
                : portfolioItemService.create(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('PROFESSIONAL', 'ADMIN')")
    @Operation(summary = "Replace a portfolio item - a professional their own, an admin any. For an admin it is a "
            + "full replacement including the optional professionalId query parameter: leave it off and the item "
            + "is credited to no professional")
    public ResponseEntity<PortfolioItemResponse> update(@AuthenticationPrincipal UserPrincipal principal,
                                                         @PathVariable Long id,
                                                         @RequestParam(required = false) Long professionalId,
                                                         @Valid @RequestBody SavePortfolioItemRequest request) {
        return ResponseEntity.ok(principal.getRole() == Role.ADMIN
                ? portfolioItemService.updateAsAdmin(id, professionalId, request)
                : portfolioItemService.update(principal.getId(), id, request));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Publish (ACTIVE) or unpublish (DRAFT) an item without resending it (admin only). "
            + "A DRAFT is hidden from the customer app and from professional matching")
    public ResponseEntity<PortfolioItemResponse> updateStatus(@PathVariable Long id,
                                                              @Valid @RequestBody UpdatePortfolioStatusRequest request) {
        return ResponseEntity.ok(portfolioItemService.updateStatus(id, request.status()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('PROFESSIONAL', 'ADMIN')")
    @Operation(summary = "Delete a portfolio item - a professional their own, an admin any "
            + "(blocked while a booking still references it)")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal UserPrincipal principal,
                                        @PathVariable Long id) {
        if (principal.getRole() == Role.ADMIN) {
            portfolioItemService.deleteAsAdmin(id);
        } else {
            portfolioItemService.delete(principal.getId(), id);
        }
        return ResponseEntity.noContent().build();
    }
}
