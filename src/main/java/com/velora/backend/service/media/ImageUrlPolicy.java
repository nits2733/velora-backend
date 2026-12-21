package com.velora.backend.service.media;

import com.cloudinary.Cloudinary;
import com.velora.backend.service.upload.FileStorageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * Image URLs a customer or professional may store (booking inspiration photos, avatar, professional portfolio
 * images) must point at an image this app itself uploaded. Anything else - another host, {@code http:},
 * {@code javascript:}, {@code data:}, embedded credentials - is rejected, because other users' browsers and apps
 * (the admin dashboard in particular) later load or link to these values: an arbitrary host would be a tracking
 * pixel and a scheme such as {@code javascript:} a stored-XSS candidate.
 * <p>
 * With Cloudinary configured the only accepted shape is {@code https://res.cloudinary.com/<this cloud>/image/upload/...}.
 * Without it (local development) the local {@code /files/} base URL is accepted instead.
 */
@Component
public class ImageUrlPolicy {

    private static final Pattern PATH_CHARS = Pattern.compile("^[A-Za-z0-9_./~%-]+$");

    private final FileStorageService fileStorageService;
    private final String cloudName;
    private final String localBaseUrl;

    public ImageUrlPolicy(FileStorageService fileStorageService, Cloudinary cloudinary,
                          @Value("${app.storage.base-url:}") String localBaseUrl) {
        this.fileStorageService = fileStorageService;
        this.cloudName = cloudinary.config == null ? null : cloudinary.config.cloudName;
        this.localBaseUrl = localBaseUrl == null ? "" : localBaseUrl.trim();
    }

    /**
     * @param url   the value from the request (null/blank means "no image" and passes)
     * @param field the request field name, for the error message
     * @throws IllegalArgumentException (HTTP 400) when the URL is not one of this app's own image URLs
     */
    public void requireOwnImage(String url, String field) {
        if (url == null || url.isBlank()) {
            return;
        }
        String trimmed = url.trim();
        if (!isOwnImage(trimmed)) {
            throw new IllegalArgumentException(field + " must be an image uploaded through the app");
        }
    }

    boolean isOwnImage(String url) {
        if (url.contains("..")) {
            return false; // no path traversal segments
        }
        if (fileStorageService.isRemote()) {
            String prefix = "https://res.cloudinary.com/" + cloudName + "/image/upload/";
            return cloudName != null && url.startsWith(prefix) && PATH_CHARS.matcher(url.substring(prefix.length())).matches()
                    && !url.substring(prefix.length()).isEmpty();
        }
        return !localBaseUrl.isEmpty() && url.startsWith(localBaseUrl + "/")
                && PATH_CHARS.matcher(url.substring(localBaseUrl.length() + 1)).matches();
    }
}
