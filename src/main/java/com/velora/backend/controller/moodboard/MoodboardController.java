package com.velora.backend.controller.moodboard;

import com.velora.backend.dto.moodboard.MoodboardResponse;
import com.velora.backend.dto.moodboard.MoodboardsResponse;
import com.velora.backend.dto.moodboard.ReplaceMoodboardRequest;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.moodboard.MoodboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/moodboards")
@RequiredArgsConstructor
@Tag(name = "Moodboards", description = "A customer saved materials, palette picks and designs")
public class MoodboardController {

    private final MoodboardService moodboardService;

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "List the current customer moodboards")
    public ResponseEntity<MoodboardsResponse> list(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(moodboardService.list(principal.getId()));
    }

    @PutMapping("/{key}")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Make a moodboard hold exactly these items (idempotent)")
    public ResponseEntity<MoodboardResponse> replace(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String key,
            @Valid @RequestBody ReplaceMoodboardRequest request) {
        return ResponseEntity.ok(moodboardService.replace(principal.getId(), key, request.items()));
    }
}
