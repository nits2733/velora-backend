package com.velora.backend.dto.media;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Result of an upload. The camelCase fields ({@code secureUrl}, {@code publicId}) are the original contract; the
 * snake_case duplicates ({@code secure_url}, {@code public_id}) mirror Cloudinary's own names so a client can use
 * either spelling. Both carry the same values.
 */
public record MediaUploadResponse(
        String secureUrl,
        String publicId,
        String format,
        Long bytes,
        Integer width,
        Integer height
) {

    @JsonProperty("secure_url")
    public String snakeSecureUrl() {
        return secureUrl;
    }

    @JsonProperty("public_id")
    public String snakePublicId() {
        return publicId;
    }
}
