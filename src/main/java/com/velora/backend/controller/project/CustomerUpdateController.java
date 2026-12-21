package com.velora.backend.controller.project;

import com.velora.backend.dto.project.CustomerUpdateResponse;
import com.velora.backend.dto.project.SaveCustomerUpdateRequest;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.project.CustomerUpdateService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','STAFF')")
@Tag(name = "Customer updates", description = "Admin-authored progress updates shown to the customer")
public class CustomerUpdateController {

    private static final int MAX_PAGE_SIZE = 50;
    private final CustomerUpdateService updates;

    @GetMapping("/projects/{projectId}/customer-updates")
    public ResponseEntity<PageResponse<CustomerUpdateResponse>> projectUpdates(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long projectId,
                                                                               @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(updates.listForProject(p, projectId, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE))));
    }

    @PostMapping("/projects/{projectId}/customer-updates")
    @Operation(summary = "Draft a progress update for the customer")
    public ResponseEntity<CustomerUpdateResponse> draft(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long projectId, @Valid @RequestBody SaveCustomerUpdateRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(updates.create(p, projectId, body));
    }

    @PutMapping("/customer-updates/{id}")
    public ResponseEntity<CustomerUpdateResponse> editUpdate(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id, @Valid @RequestBody SaveCustomerUpdateRequest body) {
        return ResponseEntity.ok(updates.update(p, id, body));
    }

    @PostMapping("/customer-updates/{id}/publish")
    public ResponseEntity<CustomerUpdateResponse> publish(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(updates.publish(p, id));
    }

    @PostMapping("/customer-updates/{id}/withdraw")
    public ResponseEntity<CustomerUpdateResponse> withdraw(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(updates.withdraw(p, id));
    }
}
