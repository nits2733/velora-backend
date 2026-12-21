package com.velora.backend.service.media;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.velora.backend.dto.media.MediaUploadResponse;
import com.velora.backend.exception.MediaUploadException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class CloudinaryMediaService implements MediaUploadService {

    private final Cloudinary cloudinary;
    private final com.velora.backend.config.MediaUploadProperties mediaUploadProperties;

    @Override
    public MediaUploadResponse uploadImage(MultipartFile file, String folder) {
        validateFile(file);
        byte[] data;
        try {
            data = ImageMetadataStripper.strip(file.getBytes());
        } catch (IOException e) {
            log.error("Failed to read file bytes for upload: {}", e.getMessage());
            throw new MediaUploadException("Failed to read uploaded file", e);
        }
        return doUpload(data, folder);
    }

    @Override
    public MediaUploadResponse uploadImageBytes(byte[] bytes, String contentType, String folder) {
        if (bytes == null || bytes.length == 0) {
            throw new MediaUploadException("Please select a valid non-empty file to upload");
        }
        return doUpload(bytes, folder);
    }

    private MediaUploadResponse doUpload(byte[] data, String folder) {
        String targetFolder = (folder != null && !folder.isBlank())
                ? "velora/" + folder.trim()
                : "velora/uploads";

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> params = ObjectUtils.asMap(
                    "folder", targetFolder,
                    "resource_type", "image",
                    "use_filename", false,
                    "unique_filename", true
            );

            @SuppressWarnings("unchecked")
            Map<String, Object> result = cloudinary.uploader().upload(data, params);

            String secureUrl = (String) result.get("secure_url");
            String publicId = (String) result.get("public_id");
            String format = (String) result.get("format");

            Long bytes = result.get("bytes") instanceof Number n ? n.longValue() : (long) data.length;
            Integer width = result.get("width") instanceof Number n ? n.intValue() : null;
            Integer height = result.get("height") instanceof Number n ? n.intValue() : null;

            log.info("Successfully uploaded media asset with public_id={} to folder={}", publicId, targetFolder);
            return new MediaUploadResponse(secureUrl, publicId, format, bytes, width, height);

        } catch (Exception e) {
            log.error("Cloudinary upload failed: {}", e.getMessage());
            throw new MediaUploadException("Failed to upload media to cloud storage", e);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void deleteImage(String publicId) {
        if (!CloudinaryAssetResolver.isManaged(publicId)) {
            throw new MediaUploadException("Refusing to destroy an asset outside the managed catalogue folders");

        }
        try {
            Map<String, Object> result = cloudinary.uploader().destroy(publicId,
                    ObjectUtils.asMap("resource_type", "image", "invalidate", true));
            Object outcome = result == null ? null : result.get("result");
            // "ok" = destroyed, "not found" = already gone; anything else is a failure worth retrying.
            if (!"ok".equals(outcome) && !"not found".equals(outcome)) {
                throw new MediaUploadException("Cloudinary refused to destroy " + publicId + ": " + outcome);
            }
        } catch (MediaUploadException e) {
            throw e;
        } catch (Exception e) {
            log.error("Cloudinary destroy failed for {}: {}", publicId, e.getMessage());
            throw new MediaUploadException("Failed to delete media from cloud storage", e);
        }
    }

    @Override
    public void validate(MultipartFile file) {
        validateFile(file);
    }

    /** True when the leading bytes are those of a JPEG, PNG or WebP file - the declared content type is not trusted. */
    static boolean looksLikeSupportedImage(byte[] b) {
        if (b == null || b.length < 12) {
            return false;
        }
        boolean jpeg = (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
        boolean png = (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
        boolean webp = b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
        return jpeg || png || webp;
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new MediaUploadException("Please select a valid non-empty file to upload");
        }

        if (file.getSize() > mediaUploadProperties.getMaxFileSize()) {
            long maxMb = mediaUploadProperties.getMaxFileSize() / (1024 * 1024);
            throw new MediaUploadException("File size (" + (file.getSize() / (1024 * 1024)) + "MB) exceeds maximum permitted limit of " + maxMb + "MB");
        }

        String contentType = file.getContentType();
        if (contentType == null || !mediaUploadProperties.getAllowedContentTypes().contains(contentType.toLowerCase())) {
            throw new MediaUploadException("Invalid file type '" + contentType + "'. Only JPEG, PNG, and WebP images are allowed.");
        }

        try {
            if (!looksLikeSupportedImage(file.getBytes())) {
                throw new MediaUploadException("File content is not a valid JPEG, PNG, or WebP image");
            }
        } catch (IOException e) {
            throw new MediaUploadException("Failed to read uploaded file", e);
        }
    }
}
