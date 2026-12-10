package com.velora.backend.controller.media;

import com.velora.backend.dto.media.MediaCleanupStatusResponse;
import com.velora.backend.dto.media.MediaUploadResponse;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.media.CloudinaryCleanupService;
import com.velora.backend.service.media.MediaFolderPolicy;
import com.velora.backend.service.media.MediaUploadService;
import com.velora.backend.service.common.RateLimiterService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/media")
@RequiredArgsConstructor
@Tag(name = "Media", description = "Secure media asset upload and management")
@SecurityRequirement(name = "bearerAuth")
public class MediaUploadController {

    private final MediaUploadService mediaUploadService;
    private final RateLimiterService rateLimiterService;
    private final MediaFolderPolicy mediaFolderPolicy;
    private final CloudinaryCleanupService cleanupService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Upload an image (JPEG, PNG, WebP, max 10MB) to Cloudinary (rate-limited). Returns secure_url and public_id. "
            + "Folders portfolio / categories are admin-only; any signed-in user may use others (avatars, inspiration, ...)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<MediaUploadResponse> upload(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "folder", required = false, defaultValue = "uploads") String folder,
            HttpServletRequest request
    ) {
        String authorizedFolder = mediaFolderPolicy.authorize(folder, principal.getRole());
        String identifier = principal != null ? "user:" + principal.getId() : "ip:" + extractClientIp(request);
        rateLimiterService.checkMediaUploadRateLimit(identifier);

        MediaUploadResponse response = mediaUploadService.uploadImage(file, authorizedFolder);
        if (mediaFolderPolicy.isTrackedCatalogueFolder(authorizedFolder)) {
            // Admin catalogue upload: remember it until it is attached to a record, so an abandoned one can expire.
            cleanupService.trackUpload(response.publicId(), response.secureUrl(), "velora/" + authorizedFolder, principal.getId());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/cleanup/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cloudinary lifecycle counters: unattached uploads awaiting expiry, pending and failed cleanup tasks (admin only)")
    public ResponseEntity<MediaCleanupStatusResponse> cleanupStatus() {
        return ResponseEntity.ok(cleanupService.status());
    }

    private String extractClientIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isBlank()) {
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
