package com.velora.backend.dto.portfolio;

import com.velora.backend.entity.portfolio.PortfolioStatus;

import java.util.List;

/**
 * What the admin portfolio list can be narrowed by. All optional. {@code styles} matches an item carrying ANY of
 * the labels. {@code search} matches the title, description, a style label, or a reference like {@code PRT-108}
 * or a bare id.
 */
public record PortfolioSearchFilter(
        Long categoryId,
        String search,
        List<String> styles,
        Long professionalId,
        PortfolioStatus status
) {
}
