package com.velora.backend.controller.booking;

import com.velora.backend.dto.booking.AddInspirationImageRequest;
import com.velora.backend.dto.booking.AdminBookingFilter;
import com.velora.backend.dto.booking.AssignProfessionalRequest;
import com.velora.backend.dto.booking.AssignmentDeclineResponse;
import com.velora.backend.dto.booking.BookingCountsResponse;
import com.velora.backend.dto.booking.BookingRequest;
import com.velora.backend.dto.booking.BookingResponse;
import com.velora.backend.dto.booking.BookingStatusUpdateRequest;
import com.velora.backend.dto.booking.BookingTimelineEventResponse;
import com.velora.backend.dto.booking.ProfessionalMatchResponse;
import com.velora.backend.dto.booking.ReasonRequest;
import com.velora.backend.dto.booking.ReassignProfessionalRequest;
import com.velora.backend.dto.booking.RecordDeclineRequest;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.user.Role;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.booking.BookingService;
import com.velora.backend.service.professional.ProfessionalMatchingService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
@Tag(name = "Bookings", description = "Full Home Services and Individual Service booking lifecycle")
public class BookingController {

    private static final int MAX_PAGE_SIZE = 50;

    private final BookingService bookingService;
    private final ProfessionalMatchingService professionalMatchingService;

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Create a booking - Full Home Services or Individual Service; always starts "
            + "awaiting admin assignment, the customer never names a professional directly")
    public ResponseEntity<BookingResponse> create(@AuthenticationPrincipal UserPrincipal principal,
                                                   @Valid @RequestBody BookingRequest request) {
        BookingResponse response = bookingService.createBooking(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @Operation(summary = "List bookings for the current user (customer sees own newest first, professional sees "
            + "assigned by scheduled date, admin sees every booking urgent-first then newest). Optional repeatable "
            + "status filter; actionNeeded=true (customers only) keeps active bookings whose quotation is waiting "
            + "for an answer. Admin only: requestType, categoryId, city, urgent, assigned, professionalId, "
            + "customerId, from/to (yyyy-MM-dd, inclusive) and q (booking id, customer or professional name, "
            + "customer email, location/city)")
    public ResponseEntity<PageResponse<BookingResponse>> getBookings(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) List<BookingStatus> status,
            @RequestParam(defaultValue = "false") boolean actionNeeded,
            @RequestParam(required = false) RequestType requestType,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) Boolean urgent,
            @RequestParam(required = false) Boolean assigned,
            @RequestParam(required = false) Long professionalId,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        if (principal.getRole() == Role.ADMIN) {
            Sort adminSort = Sort.by(Sort.Direction.DESC, "urgent")
                    .and(Sort.by(Sort.Direction.DESC, "createdAt"))
                    .and(Sort.by(Sort.Direction.DESC, "id"));
            AdminBookingFilter filter = new AdminBookingFilter(status, requestType, categoryId, city, urgent,
                    assigned, professionalId, customerId,
                    from == null ? null : from.atStartOfDay(ZoneOffset.UTC).toInstant(),
                    to == null ? null : to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant(),
                    q);
            return ResponseEntity.ok(bookingService.getBookingsForAdmin(filter,
                    PageRequest.of(Math.max(page, 0), safeSize, adminSort)));
        }
        // id breaks ties so paging never repeats or skips rows that share a timestamp.
        Sort sort = principal.getRole() == Role.PROFESSIONAL
                ? Sort.by(Sort.Direction.DESC, "scheduledAt")
                : Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
        Pageable pageable = PageRequest.of(Math.max(page, 0), safeSize, sort);

        return ResponseEntity.ok(bookingService.getBookingsForUser(
                principal.getId(), principal.getRole(), status, actionNeeded, pageable));
    }

    @GetMapping("/counts")
    @Operation(summary = "Per-status booking totals for the current user, plus how many quotations await "
            + "the customer's answer")
    public ResponseEntity<BookingCountsResponse> counts(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(bookingService.getCounts(principal.getId(), principal.getRole()));
    }

    @GetMapping("/awaiting-assignment")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List bookings awaiting professional assignment, urgent first and then oldest first (admin only)")
    public ResponseEntity<PageResponse<BookingResponse>> awaitingAssignment(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "urgent").and(Sort.by(Sort.Direction.ASC, "createdAt")));

        return ResponseEntity.ok(bookingService.getBookingsAwaitingAssignment(pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single booking's details")
    public ResponseEntity<BookingResponse> getById(@AuthenticationPrincipal UserPrincipal principal,
                                                    @PathVariable Long id) {
        return ResponseEntity.ok(bookingService.getById(principal.getId(), principal.getRole(), id));
    }

    @GetMapping("/{id}/timeline")
    @Operation(summary = "Get the status-timeline audit trail for a booking (participant or admin only)")
    public ResponseEntity<List<BookingTimelineEventResponse>> timeline(@AuthenticationPrincipal UserPrincipal principal,
                                                                        @PathVariable Long id) {
        return ResponseEntity.ok(bookingService.getTimeline(principal.getId(), principal.getRole(), id));
    }

    @PostMapping("/{id}/inspiration-images")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Attach an inspiration/moodboard image to a booking (owning customer only)")
    public ResponseEntity<BookingResponse> addInspirationImage(@AuthenticationPrincipal UserPrincipal principal,
                                                                 @PathVariable Long id,
                                                                 @Valid @RequestBody AddInspirationImageRequest request) {
        return ResponseEntity.ok(bookingService.addInspirationImage(principal.getId(), id, request.imageUrl()));
    }

    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    @Operation(summary = "Cancel a booking before completion - the owning customer, or an admin on their behalf "
            + "(the customer is then notified); the body with an optional reason may be omitted")
    public ResponseEntity<BookingResponse> cancel(@AuthenticationPrincipal UserPrincipal principal,
                                                   @PathVariable Long id,
                                                   @Valid @RequestBody(required = false) ReasonRequest request) {
        String reason = request == null ? null : request.reason();
        var code = request == null ? null : request.reasonCode();
        if (principal.getRole() == Role.ADMIN) {
            return ResponseEntity.ok(bookingService.cancelAsAdmin(id, reason, code));
        }
        return ResponseEntity.ok(bookingService.cancel(principal.getId(), id, reason, code));

    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('PROFESSIONAL')")
    @Operation(summary = "Update booking status (assigned professional only)")
    public ResponseEntity<BookingResponse> updateStatus(@AuthenticationPrincipal UserPrincipal principal,
                                                          @PathVariable Long id,
                                                          @Valid @RequestBody BookingStatusUpdateRequest request) {
        return ResponseEntity.ok(bookingService.updateStatus(principal.getId(), id, request.status()));
    }

    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Assign a professional to a booking awaiting assignment (admin only)")
    public ResponseEntity<BookingResponse> assign(@PathVariable Long id,
                                                   @Valid @RequestBody AssignProfessionalRequest request) {
        return ResponseEntity.ok(bookingService.assignProfessional(id, request.professionalId()));
    }

    @PatchMapping("/{id}/reassign")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Swap the assigned professional while they have not accepted yet - status PENDING only "
            + "(admin only). The old professional, the new one and the customer are all notified")
    public ResponseEntity<BookingResponse> reassign(@PathVariable Long id,
                                                     @Valid @RequestBody ReassignProfessionalRequest request) {
        return ResponseEntity.ok(bookingService.reassignProfessional(id, request.professionalId(), request.reason()));
    }

    @PostMapping("/{id}/assignment-declines")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Record that the assigned professional turned the job down, with their reason (admin only). "
            + "Only while status is PENDING. The booking goes back to PENDING_ASSIGNMENT with no professional, every admin "
            + "gets an ASSIGNMENT_DECLINED alert, and nobody else is told")
    public ResponseEntity<BookingResponse> recordDecline(@AuthenticationPrincipal UserPrincipal principal,
                                                          @PathVariable Long id,
                                                          @Valid @RequestBody RecordDeclineRequest request) {
        return ResponseEntity.ok(bookingService.recordAssignmentDecline(id, principal.getId(), request.reason()));
    }

    @GetMapping("/{id}/assignment-declines")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Who declined this booking and why, newest first (admin only)")
    public ResponseEntity<List<AssignmentDeclineResponse>> declines(@PathVariable Long id) {
        return ResponseEntity.ok(bookingService.getAssignmentDeclines(id));
    }

    @GetMapping("/{id}/recommendations")

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Rank candidate professionals, with the score breakdown, for a booking awaiting assignment "
            + "or still waiting for its professional to accept (admin only)")
    public ResponseEntity<List<ProfessionalMatchResponse>> recommendations(@PathVariable Long id) {
        return ResponseEntity.ok(professionalMatchingService.recommend(id));
    }
}
