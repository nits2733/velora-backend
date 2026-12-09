package com.velora.backend.service.portfolio;

import com.velora.backend.dto.portfolio.ExploreDesignDetailResponse;
import com.velora.backend.dto.portfolio.ExploreDesignResponse;
import com.velora.backend.dto.portfolio.ExploreSearchFilter;
import com.velora.backend.dto.portfolio.PortfolioStatsResponse.StyleCount;
import com.velora.backend.entity.portfolio.InteriorDesignDetails;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioItemImage;
import com.velora.backend.entity.portfolio.PortfolioItemStyleTag;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import com.velora.backend.repository.portfolio.PortfolioItemSpecifications;
import com.velora.backend.util.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The customer-facing view of the portfolio: designs that are ACTIVE and whose category is switched on, with
 * nothing about who made them or how they are tracked internally. Public and read-only, so it is cached; the
 * admin-side services evict the caches whenever a design or category changes.
 */
@Service
@RequiredArgsConstructor
public class ExploreService {

    /** Longest summary shown on a card. */
    static final int SUMMARY_LENGTH = 140;

    private final PortfolioItemRepository portfolioItemRepository;

    /**
     * @param sortBy {@code curated} (default) - the admin's display order first, then newest - or {@code newest}
     */
    @Cacheable(value = "exploreDesigns",
            key = "'list|' + #filter.categoryId + '|' + #filter.styles + '|' + #filter.search + '|' + #sortBy + '|' + #page + '|' + #size")
    @Transactional(readOnly = true)
    public PageResponse<ExploreDesignResponse> list(ExploreSearchFilter filter, String sortBy, int page, int size) {
        Specification<PortfolioItem> spec = Specification
                .where(PortfolioItemSpecifications.hasStatus(PortfolioStatus.ACTIVE))
                .and(PortfolioItemSpecifications.inVisibleCategory())
                .and(PortfolioItemSpecifications.inCategoryFamily(filter.categoryId()))
                .and(PortfolioItemSpecifications.hasAnyStyle(filter.styles()))
                .and(PortfolioItemSpecifications.matchesText(filter.search()));

        Sort newest = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        Sort sort = "newest".equals(sortBy) ? newest
                : Sort.by(Sort.Order.asc("curatedRank")).and(newest);

        Page<PortfolioItem> items = portfolioItemRepository.findAll(spec, PageRequest.of(page, size, sort));
        return PageResponse.from(items.map(this::toRow));
    }

    @Cacheable(value = "exploreDesigns", key = "'detail|' + #id")
    @Transactional(readOnly = true)
    public ExploreDesignDetailResponse get(Long id) {
        PortfolioItem item = portfolioItemRepository.findById(id)
                .filter(candidate -> candidate.getStatus() == PortfolioStatus.ACTIVE)
                .filter(candidate -> categoryVisible(candidate))
                .orElseThrow(() -> new ResourceNotFoundException("Design not found: " + id));
        InteriorDesignDetails details = item.getInteriorDesignDetails();
        return new ExploreDesignDetailResponse(
                item.getId(), item.getTitle(), item.getDescription(),
                item.getCategory().getId(), item.getCategory().getName(),
                item.getCoverImageUrl(), item.getCoverAspectRatio(), item.getBadge(),
                tagsOf(item),
                item.getImages().stream().map(PortfolioItemImage::getImageUrl).toList(),
                details == null ? null : details.getPriceEstimate(),
                details == null ? null : details.getAreaSqft(),
                details == null ? null : details.getProjectDuration(),
                details == null ? null : details.getRoomSize(),
                details == null ? null : details.getBudgetMin(),
                details == null ? null : details.getBudgetMax(),
                details == null ? null : details.getMaterials(),
                item.getCreatedAt());
    }

    /** Style labels on visible designs with how many carry each, most used first - the app's style filter. */
    @Cacheable(value = "exploreStyles", key = "'styles'")
    @Transactional(readOnly = true)
    public List<StyleCount> styles() {
        Map<String, long[]> counts = new HashMap<>();
        Map<String, String> spelling = new HashMap<>();
        for (PortfolioItem item : portfolioItemRepository.findAllByOrderByIdDesc()) {
            if (item.getStatus() != PortfolioStatus.ACTIVE || !categoryVisible(item)) {
                continue;
            }
            for (PortfolioItemStyleTag tag : item.getStyleTags()) {
                String key = tag.getTag().toLowerCase(Locale.ROOT);
                counts.computeIfAbsent(key, k -> new long[1])[0]++;
                spelling.putIfAbsent(key, tag.getTag());
            }
        }
        return counts.entrySet().stream()
                .map(entry -> new StyleCount(spelling.get(entry.getKey()), entry.getValue()[0]))
                .sorted(Comparator.comparingLong(StyleCount::count).reversed()
                        .thenComparing(style -> style.name().toLowerCase(Locale.ROOT)))
                .toList();
    }

    private ExploreDesignResponse toRow(PortfolioItem item) {
        InteriorDesignDetails details = item.getInteriorDesignDetails();
        return new ExploreDesignResponse(
                item.getId(), item.getTitle(), summaryOf(item.getDescription()),
                item.getCategory().getId(), item.getCategory().getName(),
                item.getCoverImageUrl(), item.getCoverAspectRatio(), item.getBadge(),
                tagsOf(item), item.getImages().size(),
                details == null ? null : details.getPriceEstimate(),
                item.getCreatedAt());
    }

    private static boolean categoryVisible(PortfolioItem item) {
        return item.getCategory().isActive()
                && (item.getCategory().getParent() == null || item.getCategory().getParent().isActive());
    }

    private static List<String> tagsOf(PortfolioItem item) {
        return item.getStyleTags().stream().map(PortfolioItemStyleTag::getTag).toList();
    }

    /** The description cut at a word boundary, for a card; null when there is none. */
    static String summaryOf(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        String text = description.trim().replaceAll("\\s+", " ");
        if (text.length() <= SUMMARY_LENGTH) {
            return text;
        }
        int cut = text.lastIndexOf(' ', SUMMARY_LENGTH);
        return text.substring(0, cut > SUMMARY_LENGTH / 2 ? cut : SUMMARY_LENGTH).stripTrailing() + "…";
    }
}
