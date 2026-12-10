package com.velora.backend.controller.admin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.velora.backend.dto.offer.AdminOfferResponse;
import com.velora.backend.dto.offer.OfferActiveRequest;
import com.velora.backend.dto.offer.OfferPatch;
import com.velora.backend.dto.offer.OfferRequest;
import com.velora.backend.service.offer.OfferService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/offers")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin offers", description = "Publish the home offer banner shown in the customer app")
public class AdminOfferController {

    private final OfferService offerService;
    private final ObjectMapper objectMapper;

    @GetMapping
    @Operation(summary = "Every offer (including off and expired ones), in display order, with a computed status "
            + "LIVE / SCHEDULED / EXPIRED / OFF")
    public ResponseEntity<List<AdminOfferResponse>> list() {
        return ResponseEntity.ok(offerService.listAll());
    }

    @PostMapping
    @Operation(summary = "Create an offer. 400 on a missing title, bad date range or a SERVICE/CATEGORY target that is "
            + "missing, unknown or inactive")
    public ResponseEntity<AdminOfferResponse> create(@RequestBody OfferRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(offerService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an offer: an omitted field keeps its value, an explicit null clears a nullable one")
    public ResponseEntity<AdminOfferResponse> update(@PathVariable Long id, @RequestBody JsonNode body) {
        return ResponseEntity.ok(offerService.update(id, OfferPatch.from(body, objectMapper)));
    }

    @PatchMapping("/{id}/active")
    @Operation(summary = "Quick publish / unpublish")
    public ResponseEntity<AdminOfferResponse> setActive(@PathVariable Long id, @Valid @RequestBody OfferActiveRequest request) {
        return ResponseEntity.ok(offerService.setActive(id, request.active()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete an offer (its uploaded image is queued for cleanup)")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        offerService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
