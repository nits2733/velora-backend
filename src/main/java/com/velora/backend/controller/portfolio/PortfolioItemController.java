package com.velora.backend.controller.portfolio;

import com.velora.backend.dto.portfolio.PortfolioItemResponse;
import com.velora.backend.dto.portfolio.PortfolioItemSummaryResponse;
import com.velora.backend.dto.portfolio.SavePortfolioItemRequest;
import com.velora.backend.entity.user.Role;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.portfolio.PortfolioItemService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
    @Operation(summary = "Search/browse the portfolio catalog with pagination and filters (admin only)")
    public ResponseEntity<PageResponse<PortfolioItemSummaryResponse>> search(
            @RequestParam(required = false) Long category,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String style,
            @RequestParam(required = false) Long professionalId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "Sort field: createdAt, priceEstimate, title")
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {

        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        Sort.Direction sortDirection = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(sortDirection, sanitizeSortField(sortBy)));

        return ResponseEntity.ok(portfolioItemService.search(category, search, style, professionalId, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get portfolio item details by id (admin only)")
    public ResponseEntity<PortfolioItemResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(portfolioItemService.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('PROFESSIONAL', 'ADMIN')")
    @Operation(summary = "Upload a new portfolio item. A professional adds to their own portfolio; an admin adds on "
            + "a professional's behalf and must name them with the professionalId query parameter")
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
    @Operation(summary = "Replace a portfolio item - a professional their own, an admin any")
    public ResponseEntity<PortfolioItemResponse> update(@AuthenticationPrincipal UserPrincipal principal,
                                                         @PathVariable Long id,
                                                         @Valid @RequestBody SavePortfolioItemRequest request) {
        return ResponseEntity.ok(principal.getRole() == Role.ADMIN
                ? portfolioItemService.updateAsAdmin(id, request)
                : portfolioItemService.update(principal.getId(), id, request));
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

    private String sanitizeSortField(String sortBy) {
        return switch (sortBy) {
            case "priceEstimate" -> "interiorDesignDetails.priceEstimate";
            case "title" -> "title";
            default -> "createdAt";
        };
    }
}
