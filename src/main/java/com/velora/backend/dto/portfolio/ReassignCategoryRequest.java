package com.velora.backend.dto.portfolio;

import jakarta.validation.constraints.NotNull;

/**
 * Move every portfolio item of a category into {@code targetCategoryId}. With {@code deleteSource} the emptied
 * category is deleted in the same transaction - which only succeeds if no subcategory or booking still uses it.
 */
public record ReassignCategoryRequest(
        @NotNull Long targetCategoryId,
        Boolean deleteSource
) {
    public boolean shouldDeleteSource() {
        return Boolean.TRUE.equals(deleteSource);
    }
}
