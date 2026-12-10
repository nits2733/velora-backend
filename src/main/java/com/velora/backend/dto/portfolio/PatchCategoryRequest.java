package com.velora.backend.dto.portfolio;

import com.velora.backend.entity.portfolio.ServiceGroup;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Partial update: a field that is omitted (or null) is left exactly as it is. To <em>clear</em> an optional text
 * field - {@code description}, {@code imageUrl}, {@code icon}, {@code blurb}, {@code scope}, {@code browseGroup} -
 * send an empty string; {@code typicalJobs: []} clears the list. {@code displayOrder} can be changed but not
 * cleared (use PUT for that). Moving a category to another parent is not supported here (use PUT).
 * {@code serviceGroup} applies to top-level categories only; subcategories inherit it.
 */
public record PatchCategoryRequest(
        @Size(min = 1, max = 100) String name,
        @Size(max = 500) String description,
        ServiceGroup serviceGroup,
        @Size(max = 1000) String imageUrl,
        @Size(max = 500) String imagePublicId,
        Boolean active,
        @Min(0) @Max(9999) Integer displayOrder,
        @Pattern(regexp = "^$|^[a-z0-9-]{1,40}$", message = "must be a lower-case icon name such as 'droplet'") String icon,
        @Size(max = 300) String blurb,
        @Size(max = 300) String scope,
        @Size(max = 60) String browseGroup,
        @Size(max = 10) List<@jakarta.validation.constraints.NotBlank @Size(max = 80) String> typicalJobs
) {
}
