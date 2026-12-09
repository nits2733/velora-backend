package com.velora.backend.dto.portfolio;

import com.velora.backend.entity.portfolio.ServiceGroup;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** {@code active} defaults to true. {@code icon} is a lower-case icon name such as "droplet" or "edit-3". */
public record CreateCategoryRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description,
        ServiceGroup serviceGroup,
        @Size(max = 1000) String imageUrl,
        Long parentId,
        Boolean active,
        @Min(0) @Max(9999) Integer displayOrder,
        @Pattern(regexp = "^[a-z0-9-]{1,40}$", message = "must be a lower-case icon name such as 'droplet'") String icon,
        @Size(max = 300) String blurb,
        @Size(max = 300) String scope,
        @Size(max = 60) String browseGroup,
        @Size(max = 10) List<@NotBlank @Size(max = 80) String> typicalJobs
) {

    /** The shape before presentation fields existed. */
    public CreateCategoryRequest(String name, String description, ServiceGroup serviceGroup, String imageUrl, Long parentId) {
        this(name, description, serviceGroup, imageUrl, parentId, null, null, null, null, null, null, null);
    }
}
