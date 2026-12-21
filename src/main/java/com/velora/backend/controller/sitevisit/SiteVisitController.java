package com.velora.backend.controller.sitevisit;

import com.velora.backend.dto.sitevisit.CancelSiteVisitRequest;
import com.velora.backend.dto.sitevisit.EnquirySummaryResponse;
import com.velora.backend.dto.sitevisit.MeasurementRequest;
import com.velora.backend.dto.sitevisit.RescheduleSiteVisitRequest;
import com.velora.backend.dto.sitevisit.ScheduleSiteVisitRequest;
import com.velora.backend.dto.sitevisit.SiteVisitListItemResponse;
import com.velora.backend.dto.sitevisit.SiteVisitMediaRequest;
import com.velora.backend.dto.sitevisit.SiteVisitRecordRequest;
import com.velora.backend.dto.sitevisit.SiteVisitResponse;
import com.velora.backend.dto.sitevisit.VisitorOptionResponse;
import com.velora.backend.entity.sitevisit.SiteVisitStatus;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.sitevisit.SiteVisitService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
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

import java.util.List;

/**
 * Internal site-visit endpoints. Role is checked here; the finer rules (scheduler vs assigned visitor) live in
 * the service. None of these is reachable by a customer.
 */
@RestController
@RequestMapping("/api/site-visits")
@RequiredArgsConstructor
@Tag(name = "Site visits", description = "Scheduling and recording site visits (internal)")
public class SiteVisitController {

    private static final int MAX_PAGE_SIZE = 50;
    private static final String INTERNAL = "hasAnyRole('ADMIN', 'STAFF')";
    private static final String SCHEDULER = "hasAuthority('PERM_SCHEDULE_SITE_VISITS')";

    private final SiteVisitService siteVisitService;

    @GetMapping("/visitors")
    @PreAuthorize(SCHEDULER)
    @Operation(summary = "Active supervisors and technical staff who can be assigned a visit")
    public ResponseEntity<List<VisitorOptionResponse>> visitors(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(siteVisitService.eligibleVisitors(principal));
    }

    @GetMapping("/enquiries/{bookingId}")
    @PreAuthorize(SCHEDULER)
    @Operation(summary = "Customer and address of a request, to confirm the right one before scheduling")
    public ResponseEntity<EnquirySummaryResponse> enquiry(@AuthenticationPrincipal UserPrincipal principal,
                                                          @PathVariable Long bookingId) {
        return ResponseEntity.ok(siteVisitService.enquirySummary(principal, bookingId));
    }

    @PostMapping
    @PreAuthorize(SCHEDULER)
    @Operation(summary = "Schedule a site visit for a request and assign the visitor")
    public ResponseEntity<SiteVisitResponse> schedule(@AuthenticationPrincipal UserPrincipal principal,
                                                      @Valid @RequestBody ScheduleSiteVisitRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(siteVisitService.schedule(principal, request.bookingId(), request));
    }

    @GetMapping
    @PreAuthorize(INTERNAL)
    @Operation(summary = "Site visits: every visit for schedulers, only your own for anyone else")
    public ResponseEntity<PageResponse<SiteVisitListItemResponse>> list(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) SiteVisitStatus status,
            @RequestParam(required = false) Long visitorId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return ResponseEntity.ok(siteVisitService.list(principal, status, visitorId,
                PageRequest.of(Math.max(page, 0), safeSize, Sort.by("scheduledAt").descending())));
    }

    @GetMapping("/{id}")
    @PreAuthorize(INTERNAL)
    @Operation(summary = "One site visit with its measurements, photos, report and handoff")
    public ResponseEntity<SiteVisitResponse> get(@AuthenticationPrincipal UserPrincipal principal,
                                                 @PathVariable Long id) {
        return ResponseEntity.ok(siteVisitService.get(principal, id));
    }

    @PutMapping("/{id}/schedule")
    @PreAuthorize(SCHEDULER)
    @Operation(summary = "Move a scheduled visit to a new time, optionally to a different visitor")
    public ResponseEntity<SiteVisitResponse> reschedule(@AuthenticationPrincipal UserPrincipal principal,
                                                        @PathVariable Long id,
                                                        @Valid @RequestBody RescheduleSiteVisitRequest request) {
        return ResponseEntity.ok(siteVisitService.reschedule(principal, id, request));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize(SCHEDULER)
    @Operation(summary = "Cancel a scheduled visit")
    public ResponseEntity<SiteVisitResponse> cancel(@AuthenticationPrincipal UserPrincipal principal,
                                                    @PathVariable Long id,
                                                    @Valid @RequestBody(required = false) CancelSiteVisitRequest request) {
        return ResponseEntity.ok(siteVisitService.cancel(principal, id, request == null ? null : request.reason()));
    }

    @PutMapping("/{id}/record")
    @PreAuthorize(INTERNAL)
    @Operation(summary = "Save customer requirements, inspection report and technical handoff (assigned visitor or scheduler)")
    public ResponseEntity<SiteVisitResponse> saveRecord(@AuthenticationPrincipal UserPrincipal principal,
                                                        @PathVariable Long id,
                                                        @Valid @RequestBody SiteVisitRecordRequest request) {
        return ResponseEntity.ok(siteVisitService.saveRecord(principal, id, request));
    }

    @PostMapping("/{id}/measurements")
    @PreAuthorize(INTERNAL)
    @Operation(summary = "Record a measured area")
    public ResponseEntity<SiteVisitResponse> addMeasurement(@AuthenticationPrincipal UserPrincipal principal,
                                                            @PathVariable Long id,
                                                            @Valid @RequestBody MeasurementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(siteVisitService.addMeasurement(principal, id, request));
    }

    @DeleteMapping("/{id}/measurements/{measurementId}")
    @PreAuthorize(INTERNAL)
    @Operation(summary = "Remove a measurement")
    public ResponseEntity<SiteVisitResponse> removeMeasurement(@AuthenticationPrincipal UserPrincipal principal,
                                                               @PathVariable Long id, @PathVariable Long measurementId) {
        return ResponseEntity.ok(siteVisitService.removeMeasurement(principal, id, measurementId));
    }

    @PostMapping("/{id}/media")
    @PreAuthorize(INTERNAL)
    @Operation(summary = "Attach an uploaded photo (folder site-visits). Video is not available yet")
    public ResponseEntity<SiteVisitResponse> addMedia(@AuthenticationPrincipal UserPrincipal principal,
                                                      @PathVariable Long id,
                                                      @Valid @RequestBody SiteVisitMediaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(siteVisitService.addMedia(principal, id, request));
    }

    @DeleteMapping("/{id}/media/{mediaId}")
    @PreAuthorize(INTERNAL)
    @Operation(summary = "Remove an attached photo")
    public ResponseEntity<SiteVisitResponse> removeMedia(@AuthenticationPrincipal UserPrincipal principal,
                                                         @PathVariable Long id, @PathVariable Long mediaId) {
        return ResponseEntity.ok(siteVisitService.removeMedia(principal, id, mediaId));
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize(INTERNAL)
    @Operation(summary = "Mark the visit completed (workflow stage 4). Needs the inspection report")
    public ResponseEntity<SiteVisitResponse> complete(@AuthenticationPrincipal UserPrincipal principal,
                                                      @PathVariable Long id) {
        return ResponseEntity.ok(siteVisitService.complete(principal, id));
    }
}
