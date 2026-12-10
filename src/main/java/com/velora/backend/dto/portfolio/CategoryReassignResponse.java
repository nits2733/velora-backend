package com.velora.backend.dto.portfolio;

/** What a reassignment did. {@code sourceDeleted} is false unless it was requested (and then it happened). */
public record CategoryReassignResponse(
        Long sourceCategoryId,
        Long targetCategoryId,
        int movedPortfolioItems,
        boolean sourceDeleted
) {
}
