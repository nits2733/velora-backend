package com.velora.backend.dto.portfolio;

import java.util.List;

/**
 * What the customer-facing design list can be narrowed by. {@code categoryId} matches a category and anything under
 * it, so picking a room also finds the designs filed under its subcategories. {@code styles} matches a design
 * carrying ANY of the labels. {@code search} matches the title, description or a style label.
 */
public record ExploreSearchFilter(
        Long categoryId,
        List<String> styles,
        String search
) {
}
