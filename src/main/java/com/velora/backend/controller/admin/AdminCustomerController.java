package com.velora.backend.controller.admin;

import com.velora.backend.dto.user.AdminCustomerResponse;
import com.velora.backend.service.user.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/customers")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin customers", description = "Customer details and contact info for operations staff")
public class AdminCustomerController {

    private static final int MAX_IDS = 50;

    private final UserService userService;

    @GetMapping
    @Operation(summary = "Several customers' contact details in one call, for a table of bookings: "
            + "?ids=1,2,3 (at most 50). Unknown ids and non-customers are left out (admin only)")
    public ResponseEntity<List<AdminCustomerResponse>> getCustomers(@RequestParam List<Long> ids) {
        if (ids.size() > MAX_IDS) {
            throw new IllegalArgumentException("At most " + MAX_IDS + " ids can be requested at once");
        }
        return ResponseEntity.ok(userService.getCustomersForAdmin(ids));
    }

    @GetMapping("/{id}")
    @Operation(summary = "A customer's contact details and booking count (admin only). Booking views carry only "
            + "the name; the dashboard looks the rest up here using the booking's customerId")
    public ResponseEntity<AdminCustomerResponse> getCustomer(@PathVariable Long id) {
        return ResponseEntity.ok(userService.getCustomerForAdmin(id));
    }
}
