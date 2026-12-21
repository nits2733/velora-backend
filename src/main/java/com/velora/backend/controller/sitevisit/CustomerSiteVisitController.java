package com.velora.backend.controller.sitevisit;

import com.velora.backend.dto.sitevisit.CustomerSiteVisitResponse;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.sitevisit.SiteVisitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/bookings/{bookingId}/site-visits")
@RequiredArgsConstructor
@Tag(name = "Site visits (customer)", description = "What a customer may see about visits to their premises")
public class CustomerSiteVisitController {

    private final SiteVisitService siteVisitService;

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Date, time, visitor name and status of the visits for your request. Nothing else is exposed")
    public ResponseEntity<List<CustomerSiteVisitResponse>> mine(@AuthenticationPrincipal UserPrincipal principal,
                                                                @PathVariable Long bookingId) {
        return ResponseEntity.ok(siteVisitService.forCustomer(principal.getId(), bookingId));
    }
}
