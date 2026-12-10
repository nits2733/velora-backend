package com.velora.backend.dto.portfolio;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * imageUrl is a Cloudinary secure_url obtained beforehand via
 * POST /api/media/upload (folder "categories") - this endpoint only attaches it to
 * the category, it does not upload anything itself. {@code publicId} is the upload's public_id; optional, since it
 * is derived from the URL when that is a delivery URL of this app's own Cloudinary account. When given it must
 * match the URL. The previous image, if it had a public id, is destroyed after this commits.
 */
public record UpdateCategoryImageRequest(
        @NotBlank @Size(max = 1000) String imageUrl,
        @Size(max = 500) String publicId
) {
    public UpdateCategoryImageRequest(String imageUrl) {
        this(imageUrl, null);
    }
}
