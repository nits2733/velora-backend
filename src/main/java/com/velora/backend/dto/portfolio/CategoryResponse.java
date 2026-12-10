package com.velora.backend.dto.portfolio;

import com.velora.backend.entity.portfolio.ServiceGroup;

import java.util.List;

/**
 * A service category. Besides the basics, it carries how the customer app presents it: {@code icon} (a Feather
 * icon name), {@code blurb} (the pitch), {@code scope} (what it covers), {@code typicalJobs} (small tags) and
 * {@code browseGroup} (the chip it sits under). {@code displayOrder} sorts the list, lower first. {@code active}
 * is false for a hidden category - only the admin sees those. Fields without a value are omitted from the JSON.
 */
public record CategoryResponse(
        Long id,
        String name,
        String description,
        ServiceGroup serviceGroup,
        String imageUrl,
        Long parentId,
        List<CategoryResponse> subcategories,
        boolean active,
        Integer displayOrder,
        String icon,
        String blurb,
        String scope,
        String browseGroup,
        List<String> typicalJobs,
        String imagePublicId
) {

    /** The shape before presentation fields existed. */
    public CategoryResponse(Long id, String name, String description, ServiceGroup serviceGroup, String imageUrl,
                            Long parentId, List<CategoryResponse> subcategories) {
        this(id, name, description, serviceGroup, imageUrl, parentId, subcategories,
                true, null, null, null, null, null, List.of(), null);
    }

    /** The shape before {@code imagePublicId} (the Cloudinary id behind {@code imageUrl}, null for legacy images). */
    public CategoryResponse(Long id, String name, String description, ServiceGroup serviceGroup, String imageUrl,
                            Long parentId, List<CategoryResponse> subcategories, boolean active, Integer displayOrder,
                            String icon, String blurb, String scope, String browseGroup, List<String> typicalJobs) {
        this(id, name, description, serviceGroup, imageUrl, parentId, subcategories, active, displayOrder, icon,
                blurb, scope, browseGroup, typicalJobs, null);
    }
}
