package com.velora.backend.service.media;

import com.cloudinary.Cloudinary;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Matcher;

import java.util.regex.Pattern;

/**
 * Works out the Cloudinary public id behind an image URL, and only when that is safe: an HTTPS delivery URL of an
 * image on this app's own Cloudinary account, inside the {@code velora/} folder this app uploads to, with no
 * transformation segment. Anything else - another host, a local {@code /files/} path, a hand-edited URL - yields
 * no public id, so the asset is never queued for destruction.
 */
@Component
public class CloudinaryAssetResolver {

    /** Every asset uploaded by {@link CloudinaryMediaService} lives under this prefix. */
    public static final String ROOT_FOLDER = "velora/";

    /**
     * The only namespaces whose assets the catalogue may ever destroy: admin-managed designs and categories, plus
     * the professionals' own portfolio submissions (same tables, same reference checks). Avatars, booking
     * inspiration, vision images and anything else under {@code velora/} are never touched.
     */
    public static final List<String> MANAGED_FOLDERS = List.of("portfolio", "categories", "category",
            "portfolio-covers", "portfolio-gallery", "pro-portfolio", "offers");

    private static final String MANAGED = "velora/(?:portfolio|categories|category|portfolio-covers|portfolio-gallery|pro-portfolio|offers)/";
    private static final Pattern DELIVERY_URL = Pattern.compile(
            "^https://res\\.cloudinary\\.com/([^/]+)/image/upload/(?:v[0-9]+/)?(" + MANAGED + "[A-Za-z0-9_/-]+)\\.[A-Za-z0-9]+$");
    private static final Pattern PUBLIC_ID = Pattern.compile("^" + MANAGED + "[A-Za-z0-9_/-]{1,460}$");

    /** True for a public id inside a namespace the catalogue manages (and so may destroy). */
    public static boolean isManaged(String publicId) {
        return publicId != null && PUBLIC_ID.matcher(publicId).matches();
    }

    private final String cloudName;

    public CloudinaryAssetResolver(Cloudinary cloudinary) {
        this.cloudName = cloudinary.config == null ? null : cloudinary.config.cloudName;
    }

    /** The public id encoded in {@code url}, or null when it cannot be identified safely. */
    public String publicIdFromUrl(String url) {
        if (url == null) {
            return null;
        }
        Matcher matcher = DELIVERY_URL.matcher(url.trim());
        if (!matcher.matches() || cloudName == null || !cloudName.equals(matcher.group(1))) {
            return null;
        }
        return matcher.group(2);
    }

    /**
     * The public id to store for {@code url}. A client-supplied id is trusted only when it is well-formed and the
     * URL actually contains it (so a caller cannot get an unrelated asset destroyed by naming it); otherwise the
     * request is rejected. With no id supplied, it is derived from the URL when safely possible.
     */
    public String resolve(String url, String suppliedPublicId) {
        if (url == null || url.isBlank()) {
            return null;
        }
        if (suppliedPublicId == null || suppliedPublicId.isBlank()) {
            return publicIdFromUrl(url);
        }
        String id = suppliedPublicId.trim();
        if (!PUBLIC_ID.matcher(id).matches() || !url.contains("/" + id + ".")) {
            throw new IllegalArgumentException("publicId does not match the image URL: " + id);
        }
        return id;
    }
}
