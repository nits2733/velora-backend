package com.velora.backend.controller.commercial;

import com.velora.backend.dto.estimate.EstimateInputResponse;
import com.velora.backend.dto.estimate.EstimateMediaRequest;
import com.velora.backend.dto.estimate.SaveEstimateInputRequest;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.estimate.EstimateInputService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Technical estimate inputs (internal). Who may read or write is decided in the service. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
@Tag(name = "Estimate inputs", description = "Materials, labour, transport and expense estimates from technical staff (internal)")
public class EstimateInputController {

    private final EstimateInputService service;

    @GetMapping("/bookings/{bookingId}/estimate-inputs")
    @Operation(summary = "Estimate inputs for a request: all of them for quotation staff, only your own for technical staff")
    public ResponseEntity<List<EstimateInputResponse>> list(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long bookingId) {
        return ResponseEntity.ok(service.list(p, bookingId));
    }

    @PostMapping("/bookings/{bookingId}/estimate-inputs")
    @Operation(summary = "Submit an estimate input (technical team, or the supervisor assigned to a site visit of this request)")
    public ResponseEntity<EstimateInputResponse> create(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long bookingId,
                                                        @Valid @RequestBody SaveEstimateInputRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(p, bookingId, r));
    }

    @PutMapping("/estimate-inputs/{id}")
    @Operation(summary = "Replace your own estimate input")
    public ResponseEntity<EstimateInputResponse> update(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                        @Valid @RequestBody SaveEstimateInputRequest r) {
        return ResponseEntity.ok(service.update(p, id, r));
    }

    @DeleteMapping("/estimate-inputs/{id}")
    @Operation(summary = "Delete your own estimate input")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        service.delete(p, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/estimate-inputs/{id}/media")
    @Operation(summary = "Attach an uploaded photo (folder estimates)")
    public ResponseEntity<EstimateInputResponse> addMedia(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                          @Valid @RequestBody EstimateMediaRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addMedia(p, id, r));
    }

    @DeleteMapping("/estimate-inputs/{id}/media/{mediaId}")
    @Operation(summary = "Remove an attached photo")
    public ResponseEntity<EstimateInputResponse> removeMedia(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                             @PathVariable Long mediaId) {
        return ResponseEntity.ok(service.removeMedia(p, id, mediaId));
    }
}
