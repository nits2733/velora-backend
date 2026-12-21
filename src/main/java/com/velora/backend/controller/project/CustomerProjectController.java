package com.velora.backend.controller.project;

import com.velora.backend.dto.project.CustomerProjectResponse;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.project.ProjectService;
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

@RestController
@RequestMapping("/api/bookings/{bookingId}/project")
@RequiredArgsConstructor
@Tag(name = "Projects (customer)", description = "What a customer may see of the project for their request")
public class CustomerProjectController {

    private final ProjectService projectService;

    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Project reference, planned dates and supervisor name. Nothing internal is exposed")
    public ResponseEntity<CustomerProjectResponse> mine(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long bookingId) {
        return ResponseEntity.ok(projectService.customerView(principal.getId(), bookingId));
    }
}
