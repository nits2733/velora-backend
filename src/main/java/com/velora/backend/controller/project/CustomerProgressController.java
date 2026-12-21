package com.velora.backend.controller.project;

import com.velora.backend.dto.project.CustomerProgressUpdateResponse;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.project.CustomerUpdateService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/bookings/{bookingId}/project/updates")
@RequiredArgsConstructor
@Tag(name = "Projects (customer)", description = "What a customer may see of the project for their request")
public class CustomerProgressController {

    private static final int MAX_PAGE_SIZE = 50;
    private final CustomerUpdateService updates;

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Progress updates Admin has published for this request. Never the internal report")
    public ResponseEntity<PageResponse<CustomerProgressUpdateResponse>> mine(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long bookingId,
                                                                             @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(updates.forCustomer(principal.getId(), bookingId,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE))));
    }
}
