package com.velora.backend.service.portfolio;

import com.velora.backend.dto.portfolio.ExploreDesignDetailResponse;
import com.velora.backend.dto.portfolio.ExploreDesignResponse;
import com.velora.backend.dto.portfolio.ExploreSearchFilter;
import com.velora.backend.dto.portfolio.PortfolioStatsResponse.StyleCount;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.InteriorDesignDetails;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioItemImage;
import com.velora.backend.entity.portfolio.PortfolioItemStyleTag;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import com.velora.backend.util.PageResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExploreServiceTest {

    @Mock private PortfolioItemRepository portfolioItemRepository;
    private ExploreService service;

    private final Category kitchen = Category.builder().id(3L).name("Kitchen").build();

    @BeforeEach
    void setUp() {
        service = new ExploreService(portfolioItemRepository);
    }

    private PortfolioItem design(long id, Category category, PortfolioStatus status, String description, String... tags) {
        PortfolioItem item = PortfolioItem.builder().id(id).title("Design " + id).description(description)
                .category(category).status(status).badge("Spa Ensuite").coverImageUrl("https://img/" + id + ".jpg")
                .coverAspectRatio(new BigDecimal("1.333")).createdAt(Instant.parse("2026-12-01T00:00:00Z")).build();
        for (int i = 0; i < tags.length; i++) {
            item.getStyleTags().add(PortfolioItemStyleTag.builder().portfolioItem(item).tag(tags[i]).sortOrder(i).build());
        }
        item.getImages().add(PortfolioItemImage.builder().portfolioItem(item).imageUrl("https://img/" + id + ".jpg").sortOrder(0).build());
        item.getImages().add(PortfolioItemImage.builder().portfolioItem(item).imageUrl("https://img/" + id + "b.jpg").sortOrder(1).build());
        return item;
    }

    // --- the card summary ----------------------------------------------------------------------------

    @Test
    void aShortDescriptionIsKeptAndABlankOneBecomesNothing() {
        assertThat(ExploreService.summaryOf("  Warm  oak\nand linen.  ")).isEqualTo("Warm oak and linen.");
        assertThat(ExploreService.summaryOf("   ")).isNull();
        assertThat(ExploreService.summaryOf(null)).isNull();
    }

    @Test
    void aLongDescriptionIsCutAtAWordBoundaryWithAnEllipsis() {
        String longText = "word ".repeat(60).trim();

        String summary = ExploreService.summaryOf(longText);

        assertThat(summary).endsWith("…");
        assertThat(summary.length()).isLessThanOrEqualTo(ExploreService.SUMMARY_LENGTH + 1);
        assertThat(summary.substring(0, summary.length() - 1)).doesNotEndWith(" ").matches("(word ?)+");
    }

    // --- the list ----------------------------------------------------------------------------------------

    @Test
    void aRowCarriesWhatACardNeedsAndNothingAboutWhoMadeIt() {
        PortfolioItem item = design(7, kitchen, PortfolioStatus.ACTIVE, "A calm kitchen.", "Japandi", "Warm Minimal");
        item.setInteriorDesignDetails(InteriorDesignDetails.builder().portfolioItem(item).priceEstimate(new BigDecimal("640000")).build());
        when(portfolioItemRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(item)));

        PageResponse<ExploreDesignResponse> page = service.list(new ExploreSearchFilter(null, null, null), "curated", 0, 20);

        ExploreDesignResponse row = page.content().get(0);
        assertThat(row.id()).isEqualTo(7L);
        assertThat(row.title()).isEqualTo("Design 7");
        assertThat(row.summary()).isEqualTo("A calm kitchen.");
        assertThat(row.categoryId()).isEqualTo(3L);
        assertThat(row.categoryName()).isEqualTo("Kitchen");
        assertThat(row.coverImageUrl()).isEqualTo("https://img/7.jpg");
        assertThat(row.coverAspectRatio()).isEqualByComparingTo("1.333");
        assertThat(row.badge()).isEqualTo("Spa Ensuite");
        assertThat(row.styleTags()).containsExactly("Japandi", "Warm Minimal");
        assertThat(row.imageCount()).isEqualTo(2);
        assertThat(row.priceEstimate()).isEqualByComparingTo("640000");
        assertThat(ExploreDesignResponse.class.getRecordComponents())
                .extracting(java.lang.reflect.RecordComponent::getName)
                .doesNotContain("professionalId", "professionalName", "status", "bookingRefCount");
    }

    @Test
    void curatedOrderPutsTheAdminsOrderFirstWithUnorderedOnesAfterAndNewestBreakingTies() {
        when(portfolioItemRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        service.list(new ExploreSearchFilter(null, null, null), "curated", 0, 20);
        service.list(new ExploreSearchFilter(null, null, null), "newest", 1, 5);
        service.list(new ExploreSearchFilter(null, null, null), "anything-else", 0, 20);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(portfolioItemRepository, org.mockito.Mockito.times(3)).findAll(any(Specification.class), pageable.capture());
        var curated = pageable.getAllValues().get(0).getSort().toList();
        assertThat(curated).hasSize(3);
        assertThat(curated.get(0).getProperty()).isEqualTo("curatedRank");
        assertThat(curated.get(0).isAscending()).isTrue();
        assertThat(curated.get(1).getProperty()).isEqualTo("createdAt");
        assertThat(curated.get(1).isDescending()).isTrue();
        var newest = pageable.getAllValues().get(1).getSort().toList();
        assertThat(newest).extracting(o -> o.getProperty()).containsExactly("createdAt", "id");
        assertThat(pageable.getAllValues().get(1).getPageNumber()).isEqualTo(1);
        assertThat(pageable.getAllValues().get(2).getSort().toList().get(0).getProperty())
                .as("an unknown sort falls back to curated").isEqualTo("curatedRank");
    }

    // --- the detail ----------------------------------------------------------------------------------------

    @Test
    void theDetailHasTheWholeGalleryAndTheProjectFacts() {
        PortfolioItem item = design(7, kitchen, PortfolioStatus.ACTIVE, "A calm kitchen.", "Japandi");
        item.setInteriorDesignDetails(InteriorDesignDetails.builder().portfolioItem(item)
                .priceEstimate(new BigDecimal("640000")).areaSqft(new BigDecimal("180")).projectDuration("8-10 weeks")
                .roomSize("15 x 12 ft").budgetMin(new BigDecimal("420000")).budgetMax(new BigDecimal("550000"))
                .materials("Matte oak").build());
        when(portfolioItemRepository.findById(7L)).thenReturn(Optional.of(item));

        ExploreDesignDetailResponse detail = service.get(7L);

        assertThat(detail.images()).containsExactly("https://img/7.jpg", "https://img/7b.jpg");
        assertThat(detail.description()).isEqualTo("A calm kitchen.");
        assertThat(detail.areaSqft()).isEqualByComparingTo("180");
        assertThat(detail.projectDuration()).isEqualTo("8-10 weeks");
        assertThat(detail.roomSize()).isEqualTo("15 x 12 ft");
        assertThat(detail.budgetMin()).isEqualByComparingTo("420000");
        assertThat(detail.budgetMax()).isEqualByComparingTo("550000");
        assertThat(detail.materials()).isEqualTo("Matte oak");
        assertThat(detail.styleTags()).containsExactly("Japandi");
    }

    @Test
    void aDraftAMissingOrAHiddenCategoryDesignIsNotFound() {
        Category hidden = Category.builder().id(4L).name("Hidden").active(false).build();
        Category child = Category.builder().id(5L).name("Child").parent(hidden).build();
        when(portfolioItemRepository.findById(1L)).thenReturn(Optional.of(design(1, kitchen, PortfolioStatus.DRAFT, "d")));
        when(portfolioItemRepository.findById(2L)).thenReturn(Optional.of(design(2, hidden, PortfolioStatus.ACTIVE, "d")));
        when(portfolioItemRepository.findById(3L)).thenReturn(Optional.of(design(3, child, PortfolioStatus.ACTIVE, "d")));
        when(portfolioItemRepository.findById(9L)).thenReturn(Optional.empty());

        for (long id : new long[] {1, 2, 3, 9}) {
            assertThatThrownBy(() -> service.get(id)).isInstanceOf(ResourceNotFoundException.class)
                    .hasMessage("Design not found: " + id);
        }
    }

    @Test
    void aDesignWithNoProjectFactsStillHasADetail() {
        when(portfolioItemRepository.findById(7L)).thenReturn(Optional.of(design(7, kitchen, PortfolioStatus.ACTIVE, null)));

        ExploreDesignDetailResponse detail = service.get(7L);

        assertThat(detail.priceEstimate()).isNull();
        assertThat(detail.areaSqft()).isNull();
        assertThat(detail.description()).isNull();
    }

    // --- styles ---------------------------------------------------------------------------------------------

    @Test
    void stylesCountOnlyVisibleActiveDesignsIgnoringCaseMostUsedFirst() {
        // The visibility rules and the counting happen in the database (see PortfolioQueriesJpaTest); the service
        // only maps the aggregated rows and must never load whole designs.
        when(portfolioItemRepository.countVisibleStyleTags()).thenReturn(List.of(
                new com.velora.backend.repository.portfolio.PortfolioStyleStats.StyleTagCount("Japandi", 2),
                new com.velora.backend.repository.portfolio.PortfolioStyleStats.StyleTagCount("Warm Minimal", 1)));

        List<StyleCount> styles = service.styles();

        assertThat(styles).containsExactly(new StyleCount("Japandi", 2), new StyleCount("Warm Minimal", 1));
        verify(portfolioItemRepository, never()).findAllByOrderByIdDesc();

    }
}
