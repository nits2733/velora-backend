package com.velora.backend.controller.upload;

import com.velora.backend.dto.upload.UploadResponse;
import com.velora.backend.entity.upload.UploadPurpose;
import com.velora.backend.entity.user.Role;
import com.velora.backend.exception.MediaUploadException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.media.CloudinaryAssetResolver;
import com.velora.backend.service.media.CloudinaryCleanupService;
import com.velora.backend.service.upload.FileStorageService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Compatibility endpoint, kept so existing clients do not break while they move to {@code POST /api/media/upload}
 * (which also returns the Cloudinary {@code public_id} and is rate-limited). Every response carries a
 * {@code Deprecation} header. Portfolio purposes are limited to admins and professionals and refuse the local-disk
 * fallback, so admin-managed images always end up on Cloudinary.
 */
@RestController
@RequestMapping("/api/uploads")
@RequiredArgsConstructor
@Tag(name = "Uploads", description = "DEPRECATED - use POST /api/media/upload. Image upload for portfolio covers, avatars, and booking inspiration photos")
public class UploadController {

    private final FileStorageService fileStorageService;
    private final CloudinaryCleanupService cleanupService;
    private final CloudinaryAssetResolver assetResolver;
    private final com.velora.backend.service.media.MediaUploadService mediaUploadService;
    private final com.velora.backend.service.common.RateLimiterService rateLimiterService;

    @PostMapping
    @Deprecated
    @Operation(deprecated = true, summary = "DEPRECATED: use POST /api/media/upload. Upload an image and receive a URL "
            + "(any signed-in user; portfolio purposes: admin or professional, Cloudinary only)")
    public ResponseEntity<UploadResponse> upload(@AuthenticationPrincipal UserPrincipal principal,
                                                  @RequestParam MultipartFile file,
                                                  @RequestParam UploadPurpose purpose) {
        // Same checks as POST /api/media/upload: size, declared type AND file signature, plus the upload rate limit.
        rateLimiterService.checkMediaUploadRateLimit("user:" + principal.getId());
        mediaUploadService.validate(file);
        boolean portfolio = purpose == UploadPurpose.PORTFOLIO_COVER || purpose == UploadPurpose.PORTFOLIO_IMAGE;
        if (portfolio) {
            if (principal.getRole() != Role.ADMIN && principal.getRole() != Role.PROFESSIONAL) {
                throw new UnauthorizedActionException("Only an admin or professional can upload portfolio images");
            }
            if (!fileStorageService.isRemote()) {
                throw new MediaUploadException("Portfolio images require cloud storage, which is not configured");
            }
        }
        String subfolder = subfolderFor(purpose, principal.getRole());
        String url = fileStorageService.store(file, subfolder);
        if (portfolio && principal.getRole() == Role.ADMIN) {
            // Admin catalogue upload through the legacy endpoint: tracked like /api/media/upload ones.
            cleanupService.trackUpload(assetResolver.publicIdFromUrl(url), url, "velora/" + subfolder, principal.getId());
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Deprecation", "true")
                .header(HttpHeaders.LINK, "</api/media/upload>; rel=\"successor-version\"")
                .body(new UploadResponse(url));
    }

    /** Admin catalogue images and professional submissions never share a namespace. */
    private String subfolderFor(UploadPurpose purpose, Role role) {
        boolean professional = role == Role.PROFESSIONAL;
        return switch (purpose) {
            case PORTFOLIO_COVER -> professional ? "pro-portfolio/covers" : "portfolio-covers";
            case PORTFOLIO_IMAGE -> professional ? "pro-portfolio/gallery" : "portfolio-gallery";
            case AVATAR -> "avatars";
            case BOOKING_INSPIRATION -> "inspiration";
        };
    }
}
