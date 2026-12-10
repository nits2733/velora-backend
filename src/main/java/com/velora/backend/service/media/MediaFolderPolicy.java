package com.velora.backend.service.media;

import com.velora.backend.entity.user.Role;
import com.velora.backend.exception.UnauthorizedActionException;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Decides who may upload into which Cloudinary folder. Portfolio and category images are admin-managed content, so
 * those folders are ADMIN-only; avatars, booking inspiration photos and the like stay open to any signed-in user.
 * Folder names are also sanitised, because they become part of the Cloudinary path.
 */
@Component
public class MediaFolderPolicy {

    /** First path segments reserved for admin-managed content. */
    static final Set<String> ADMIN_ONLY_ROOTS = Set.of("portfolio", "portfolio-covers", "portfolio-gallery",
            "categories", "category", "offers");

    /** The professionals' own portfolio submissions: a separate namespace from the admin catalogue. */
    public static final String PROFESSIONAL_PORTFOLIO_ROOT = "pro-portfolio";

    private static final Pattern SAFE_FOLDER = Pattern.compile("^[a-z0-9_-]+(/[a-z0-9_-]+){0,3}$");

    /** The normalised folder (lower-case, no surrounding slashes) the caller may upload to. */
    public String authorize(String requestedFolder, Role role) {
        String folder = requestedFolder == null || requestedFolder.isBlank()
                ? "uploads" : requestedFolder.trim().toLowerCase(Locale.ROOT).replaceAll("^/+|/+$", "");
        if (!SAFE_FOLDER.matcher(folder).matches()) {
            throw new IllegalArgumentException("Invalid folder: use lower-case letters, digits, '-' and '_', "
                    + "with up to four '/'-separated parts");
        }
        String root = folder.contains("/") ? folder.substring(0, folder.indexOf('/')) : folder;
        if (ADMIN_ONLY_ROOTS.contains(root) && role != Role.ADMIN) {
            throw new UnauthorizedActionException("Only an admin can upload to the '" + root + "' folder");
        }
        if (PROFESSIONAL_PORTFOLIO_ROOT.equals(root) && role != Role.ADMIN && role != Role.PROFESSIONAL) {
            throw new UnauthorizedActionException("Only a professional can upload to the '" + root + "' folder");
        }
        return folder;
    }

    /** Whether uploads into this folder are admin-catalogue content that is tracked until attached. */
    public boolean isTrackedCatalogueFolder(String folder) {
        String root = folder.contains("/") ? folder.substring(0, folder.indexOf('/')) : folder;
        return ADMIN_ONLY_ROOTS.contains(root);
    }

}
