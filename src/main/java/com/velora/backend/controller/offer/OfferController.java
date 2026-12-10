package com.velora.backend.controller.offer;

import com.velora.backend.dto.offer.OfferResponse;
import com.velora.backend.service.offer.OfferService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/api/offers")
@RequiredArgsConstructor
@Tag(name = "Offers", description = "Home offer banner for the customer app (public read; managed under /api/admin/offers)")
public class OfferController {

    private static final CacheControl ONE_MINUTE = CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic();

    private final OfferService offerService;

    @GetMapping("/active")
    @Operation(summary = "Live offers (switched on, started, not ended), lowest sortOrder first. [] when none. "
            + "Public; cached for 60 seconds")
    public ResponseEntity<List<OfferResponse>> active() {
        return ResponseEntity.ok().cacheControl(ONE_MINUTE).body(offerService.listActive());
    }
}
