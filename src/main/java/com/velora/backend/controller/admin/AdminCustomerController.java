package com.velora.backend.controller.admin;

import com.velora.backend.dto.user.AdminCustomerFilter;
import com.velora.backend.dto.user.AdminCustomerResponse;
import com.velora.backend.dto.user.AdminCustomerStatsResponse;
import com.velora.backend.dto.user.CustomerFlagRequest;
import com.velora.backend.dto.user.CustomerNoteRequest;
import com.velora.backend.dto.user.CustomerSegment;
import com.velora.backend.dto.user.CustomerStatus;
import com.velora.backend.dto.user.CustomerStatusRequest;
import com.velora.backend.service.user.AdminCustomerService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/admin/customers")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin customers", description = "Customer list, details and admin tools for operations staff")
public class AdminCustomerController {

    private static final int MAX_IDS = 50;
    private static final int MAX_PAGE_SIZE = 50;

    private final AdminCustomerService adminCustomerService;

    @GetMapping(params = "!ids")
    @Operation(summary = "Paged customer list with their booking and spend figures (admin only). Filters: search "
            + "(name, email or phone), city, status, segment, minSpend, minBookings. Order: sortBy (createdAt, "
            + "fullName, bookingCount, totalSpend, lastBookingAt) and direction")
    public ResponseEntity<PageResponse<AdminCustomerResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) CustomerStatus status,
            @Parameter(description = "REPEAT (2+ bookings), HIGH_VALUE (spend at or above minSpend, default 100000) or FLAGGED")
            @RequestParam(required = false) CustomerSegment segment,
            @RequestParam(required = false) BigDecimal minSpend,
            @RequestParam(required = false) Integer minBookings,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AdminCustomerFilter filter = new AdminCustomerFilter(search, city, status, segment, minSpend, minBookings,
                sortBy, "asc".equalsIgnoreCase(direction));
        return ResponseEntity.ok(adminCustomerService.list(
                filter, Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE)));
    }

    @GetMapping(params = "ids")
    @Operation(summary = "Several customers in one call, for a table of bookings: ?ids=1,2,3 (at most 50). "
            + "Unknown ids and non-customers are left out (admin only)")
    public ResponseEntity<List<AdminCustomerResponse>> getCustomers(@RequestParam List<Long> ids) {
        if (ids.size() > MAX_IDS) {
            throw new IllegalArgumentException("At most " + MAX_IDS + " ids can be requested at once");
        }
        return ResponseEntity.ok(adminCustomerService.getMany(ids));
    }

    @GetMapping("/stats")
    @Operation(summary = "Headline numbers for the customers screen: totals, new this month vs the same days last "
            + "month, active this month, repeat clients, flagged and suspended counts. Months are cut in the "
            + "optional IANA zone, default UTC (admin only)")
    public ResponseEntity<AdminCustomerStatsResponse> stats(@RequestParam(required = false) String zone) {
        return ResponseEntity.ok(adminCustomerService.stats(zone));
    }

    @GetMapping("/{id}")
    @Operation(summary = "One customer's contact details, booking and spend figures, status and admin note (admin only)")
    public ResponseEntity<AdminCustomerResponse> getCustomer(@PathVariable Long id) {
        return ResponseEntity.ok(adminCustomerService.get(id));
    }

    @PutMapping("/{id}/note")
    @Operation(summary = "Save the admin's private note about a customer (max 2000 characters); an empty note "
            + "clears it. Returns the updated customer (admin only)")
    public ResponseEntity<AdminCustomerResponse> setNote(@PathVariable Long id,
                                                         @Valid @RequestBody CustomerNoteRequest request) {
        return ResponseEntity.ok(adminCustomerService.setNote(id, request.note()));
    }

    @PatchMapping("/{id}/flag")
    @Operation(summary = "Flag a customer for review, or clear the flag. A flag is internal and changes nothing "
            + "the customer can see or do (admin only)")
    public ResponseEntity<AdminCustomerResponse> setFlag(@PathVariable Long id,
                                                         @Valid @RequestBody CustomerFlagRequest request) {
        return ResponseEntity.ok(adminCustomerService.setFlag(id, request.flagged(), request.reason()));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Suspend (reason required) or reinstate a customer. A suspended customer cannot sign in, "
            + "their sessions end and their token stops working immediately; open bookings are left for an admin "
            + "to handle (admin only)")
    public ResponseEntity<AdminCustomerResponse> setStatus(@PathVariable Long id,
                                                           @Valid @RequestBody CustomerStatusRequest request) {
        return ResponseEntity.ok(adminCustomerService.setStatus(id, request.status(), request.reason()));
    }
}
