package com.velora.backend.service.portfolio;

import com.velora.backend.dto.portfolio.PortfolioItemResponse;
import com.velora.backend.dto.portfolio.PortfolioListItemResponse;
import com.velora.backend.dto.portfolio.PortfolioSearchFilter;
import com.velora.backend.dto.portfolio.PortfolioStatsResponse;
import com.velora.backend.dto.portfolio.SavePortfolioItemRequest;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.InteriorDesignDetails;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioItemImage;
import com.velora.backend.entity.portfolio.PortfolioItemStyleTag;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.mapper.portfolio.PortfolioItemMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.repository.portfolio.PortfolioItemRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.util.PageResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The richer portfolio item: gallery, several styles, status, project facts, and what the admin screen reads. */
@ExtendWith(MockitoExtension.class)
class PortfolioItemServiceRichTest {

    @Mock private PortfolioItemRepository portfolioItemRepository;
    @Mock private UserRepository userRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private BookingRepository bookingRepository;

    private PortfolioItemService service;
    private final User owner = User.builder().id(3L).fullName("Owner Pro").role(Role.PROFESSIONAL).build();
    private final Category kitchen = Category.builder().id(8L).name("Kitchen").build();
    private final List<BookingRepository.PortfolioReferenceCount> refs = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new PortfolioItemService(org.mockito.Mockito.mock(com.velora.backend.service.media.ImageUrlPolicy.class), portfolioItemRepository, new PortfolioItemMapper(), userRepository,
                categoryRepository, bookingRepository, com.velora.backend.service.media.MediaTestSupport.resolver(), org.mockito.Mockito.mock(com.velora.backend.service.media.CloudinaryCleanupService.class));
        lenient().when(userRepository.findById(3L)).thenReturn(Optional.of(owner));
        lenient().when(categoryRepository.findById(8L)).thenReturn(Optional.of(kitchen));
        lenient().when(portfolioItemRepository.save(any(PortfolioItem.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(bookingRepository.referenceCountsForPortfolioItems(anyCollection(), anyCollection())).thenReturn(refs);
    }

    private static SavePortfolioItemRequest full() {
        return new SavePortfolioItemRequest("Warm Minimalist Kitchen", "desc", 8L, null, null, new BigDecimal("640000"),
                PortfolioStatus.ACTIVE, List.of("https://img/1.jpg", "https://img/2.jpg"), List.of("Warm Minimal", "Japandi"),
                new BigDecimal("180"), "8-10 weeks", "15 x 12 ft", new BigDecimal("420000"), new BigDecimal("550000"),
                "Matte oak, linen upholstery");
    }

    private PortfolioItem savedItem() {
        ArgumentCaptor<PortfolioItem> saved = ArgumentCaptor.forClass(PortfolioItem.class);
        verify(portfolioItemRepository).save(saved.capture());
        return saved.getValue();
    }

    private PortfolioItem existing(long id, String title, PortfolioStatus status, String... tags) {
        PortfolioItem item = PortfolioItem.builder().id(id).title(title).professional(owner).category(kitchen)
                .status(status).createdAt(Instant.parse("2026-12-01T00:00:00Z")).build();
        for (int i = 0; i < tags.length; i++) {
            item.getStyleTags().add(PortfolioItemStyleTag.builder().portfolioItem(item).tag(tags[i]).sortOrder(i).build());
        }
        lenient().when(portfolioItemRepository.findById(id)).thenReturn(Optional.of(item));
        return item;
    }

    private void referenced(long itemId, long total, long open) {
        refs.add(new BookingRepository.PortfolioReferenceCount() {
            @Override public Long getPortfolioItemId() { return itemId; }
            @Override public long getTotal() { return total; }
            @Override public Long getOpen() { return open; }
        });
    }

    // --- creating --------------------------------------------------------------------------------

    @Test
    void aFullItemKeepsItsGalleryOrderTagsAndProjectFacts() {
        PortfolioItemResponse response = service.createAsAdmin(null, full());

        PortfolioItem item = savedItem();
        assertThat(item.getImages()).extracting(PortfolioItemImage::getImageUrl).containsExactly("https://img/1.jpg", "https://img/2.jpg");
        assertThat(item.getImages()).extracting(PortfolioItemImage::getSortOrder).containsExactly(0, 1);
        assertThat(item.getCoverImageUrl()).as("cover mirrors the first image").isEqualTo("https://img/1.jpg");
        assertThat(item.getStyleTags()).extracting(PortfolioItemStyleTag::getTag).containsExactly("Warm Minimal", "Japandi");
        InteriorDesignDetails details = item.getInteriorDesignDetails();
        assertThat(details.getStyleTag()).as("primary style mirrors the first tag").isEqualTo("Warm Minimal");
        assertThat(details.getPriceEstimate()).isEqualByComparingTo("640000");
        assertThat(details.getAreaSqft()).isEqualByComparingTo("180");
        assertThat(details.getProjectDuration()).isEqualTo("8-10 weeks");
        assertThat(details.getRoomSize()).isEqualTo("15 x 12 ft");
        assertThat(details.getBudgetMin()).isEqualByComparingTo("420000");
        assertThat(details.getBudgetMax()).isEqualByComparingTo("550000");
        assertThat(details.getMaterials()).isEqualTo("Matte oak, linen upholstery");
        assertThat(response.images()).containsExactly("https://img/1.jpg", "https://img/2.jpg");
        assertThat(response.styleTags()).containsExactly("Warm Minimal", "Japandi");
        assertThat(response.status()).isEqualTo(PortfolioStatus.ACTIVE);
    }

    @Test
    void theCustomerFacingFieldsAreSavedAndClearedByAReplacement() {
        service.createAsAdmin(null, new SavePortfolioItemRequest("Curated", null, 8L, null, null, null, PortfolioStatus.ACTIVE,
                List.of("https://img/1.jpg"), List.of("Japandi"), null, null, null, null, null, null,
                2, "  Spa Ensuite  ", new BigDecimal("1.333")));
        PortfolioItem item = savedItem();
        assertThat(item.getDisplayOrder()).isEqualTo(2);
        assertThat(item.getBadge()).as("trimmed").isEqualTo("Spa Ensuite");
        assertThat(item.getCoverAspectRatio()).isEqualByComparingTo("1.333");

        when(portfolioItemRepository.findById(50L)).thenReturn(Optional.of(item));
        item.setId(50L);
        service.updateAsAdmin(50L, null, new SavePortfolioItemRequest("Curated", null, 8L, null, null, null));

        assertThat(item.getDisplayOrder()).as("a replacement without them clears them").isNull();
        assertThat(item.getBadge()).isNull();
        assertThat(item.getCoverAspectRatio()).isNull();
    }

    @Test
    void aClientThatOnlyKnowsTheOldFieldsStillWorks() {
        service.createAsAdmin(null, new SavePortfolioItemRequest("Old style", "d", 8L, "  https://img/cover.jpg ", " Japandi ",
                new BigDecimal("1000")));

        PortfolioItem item = savedItem();
        assertThat(item.getStatus()).as("no status means ACTIVE").isEqualTo(PortfolioStatus.ACTIVE);
        assertThat(item.getImages()).extracting(PortfolioItemImage::getImageUrl).containsExactly("https://img/cover.jpg");
        assertThat(item.getCoverImageUrl()).isEqualTo("https://img/cover.jpg");
        assertThat(item.getStyleTags()).extracting(PortfolioItemStyleTag::getTag).containsExactly("Japandi");
        assertThat(item.getInteriorDesignDetails().getStyleTag()).isEqualTo("Japandi");
    }

    @Test
    void aPlainTradeItemHasNoSatelliteAndNoGallery() {
        service.create(3L, new SavePortfolioItemRequest("Repaint", null, 8L, null, null, null));

        PortfolioItem item = savedItem();
        assertThat(item.getInteriorDesignDetails()).isNull();
        assertThat(item.getImages()).isEmpty();
        assertThat(item.getStyleTags()).isEmpty();
        assertThat(item.getCoverImageUrl()).isNull();
    }

    @Test
    void theListsWinOverTheOldSingleFieldsAndAreCleaned() {
        service.create(3L, new SavePortfolioItemRequest("Clean", null, 8L, "https://ignored.jpg", "Ignored", null,
                null, List.of(" https://a.jpg ", "https://A.JPG", "https://b.jpg"), List.of(" Japandi ", "japandi", "Warm Minimal"),
                null, null, null, null, null, null));

        PortfolioItem item = savedItem();
        assertThat(item.getImages()).extracting(PortfolioItemImage::getImageUrl).containsExactly("https://a.jpg", "https://b.jpg");
        assertThat(item.getStyleTags()).extracting(PortfolioItemStyleTag::getTag).containsExactly("Japandi", "Warm Minimal");
        assertThat(item.getCoverImageUrl()).isEqualTo("https://a.jpg");
    }

    @Test
    void aDraftMayBeIncompleteBecauseTheApiOnlyRequiresATitleAndCategory() {
        service.create(3L, new SavePortfolioItemRequest("Work in progress", null, 8L, null, null, null,
                PortfolioStatus.DRAFT, null, null, null, null, null, null, null, null));

        assertThat(savedItem().getStatus()).isEqualTo(PortfolioStatus.DRAFT);
    }

    @Test
    void anInvertedBudgetRangeIsRejected() {
        SavePortfolioItemRequest request = new SavePortfolioItemRequest("Bad", null, 8L, null, null, null, null, null, null,
                null, null, null, new BigDecimal("900"), new BigDecimal("100"), null);

        assertThatThrownBy(() -> service.create(3L, request)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("budgetMin");
    }

    // --- updating ---------------------------------------------------------------------------------

    @Test
    void anUpdateReplacesTheGalleryAndTagsAndKeepsStatusWhenOmitted() {
        PortfolioItem item = existing(20L, "Old", PortfolioStatus.DRAFT, "Old Style");
        item.getImages().add(PortfolioItemImage.builder().portfolioItem(item).imageUrl("https://old.jpg").sortOrder(0).build());

        service.updateAsAdmin(20L, null, new SavePortfolioItemRequest("New", "d", 8L, null, null, null, null,
                List.of("https://new1.jpg", "https://new2.jpg"), List.of("Japandi"), null, null, null, null, null, null));

        assertThat(item.getTitle()).isEqualTo("New");
        assertThat(item.getStatus()).as("omitted status is kept on update").isEqualTo(PortfolioStatus.DRAFT);
        assertThat(item.getImages()).extracting(PortfolioItemImage::getImageUrl).containsExactly("https://new1.jpg", "https://new2.jpg");
        assertThat(item.getStyleTags()).extracting(PortfolioItemStyleTag::getTag).containsExactly("Japandi");
        assertThat(item.getCoverImageUrl()).isEqualTo("https://new1.jpg");
    }

    @Test
    void anUpdateCanPublishADraftAndDropTheSatelliteWhenNothingIsGiven() {
        PortfolioItem item = existing(21L, "Draft", PortfolioStatus.DRAFT);
        item.setInteriorDesignDetails(InteriorDesignDetails.builder().portfolioItem(item).priceEstimate(new BigDecimal("5")).build());

        service.updateAsAdmin(21L, null, new SavePortfolioItemRequest("Draft", null, 8L, null, null, null,
                PortfolioStatus.ACTIVE, null, null, null, null, null, null, null, null));

        assertThat(item.getStatus()).isEqualTo(PortfolioStatus.ACTIVE);
        assertThat(item.getInteriorDesignDetails()).isNull();
    }

    // --- the admin list ---------------------------------------------------------------------------

    @Test
    void rowsCarryOwnerStatusTagsImagesAndBothReferenceCounts() {
        PortfolioItem item = existing(30L, "Kitchen", PortfolioStatus.ACTIVE, "Japandi");
        item.getImages().add(PortfolioItemImage.builder().portfolioItem(item).imageUrl("https://i.jpg").sortOrder(0).build());
        referenced(30L, 5, 2);
        Pageable pageable = org.springframework.data.domain.PageRequest.of(0, 20);
        when(portfolioItemRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(item), pageable, 1));

        PageResponse<PortfolioListItemResponse> page = service.search(
                new PortfolioSearchFilter(null, null, null, null, null), "createdAt", false, 0, 20);

        PortfolioListItemResponse row = page.content().get(0);
        assertThat(row.id()).isEqualTo(30L);
        assertThat(row.professionalName()).isEqualTo("Owner Pro");
        assertThat(row.categoryId()).isEqualTo(8L);
        assertThat(row.status()).isEqualTo(PortfolioStatus.ACTIVE);
        assertThat(row.styleTags()).containsExactly("Japandi");
        assertThat(row.images()).containsExactly("https://i.jpg");
        assertThat(row.bookingRefCount()).isEqualTo(5);
        assertThat(row.activeBookingRefCount()).isEqualTo(2);
    }

    @Test
    void aPlainSortIsPassedToTheDatabaseWithAnIdTieBreakAndAnUnknownFieldFallsBack() {
        Pageable any = org.springframework.data.domain.PageRequest.of(0, 20);
        when(portfolioItemRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), any, 0));

        service.search(new PortfolioSearchFilter(null, null, null, null, null), "priceEstimate", true, 0, 20);
        service.search(new PortfolioSearchFilter(null, null, null, null, null), "'; DROP TABLE x", false, 1, 5);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(portfolioItemRepository, org.mockito.Mockito.times(2)).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getAllValues().get(0).getSort()).isEqualTo(
                Sort.by(Sort.Direction.ASC, "interiorDesignDetails.priceEstimate").and(Sort.by(Sort.Direction.ASC, "id")));
        assertThat(pageable.getAllValues().get(1).getSort()).isEqualTo(
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        assertThat(pageable.getAllValues().get(1).getPageNumber()).isEqualTo(1);
    }

    @Test
    void mostReferencedOrdersByBookingCountThenNewestAndPagesInMemory() {
        PortfolioItem newest = existing(3, "Newest, never booked", PortfolioStatus.ACTIVE);
        PortfolioItem popular = existing(2, "Popular", PortfolioStatus.ACTIVE);
        PortfolioItem middling = existing(1, "Middling", PortfolioStatus.ACTIVE);
        referenced(2, 9, 4);
        referenced(1, 2, 0);
        // The repository hands them back newest first, as asked.
        when(portfolioItemRepository.findAll(any(Specification.class), any(Sort.class)))
                .thenReturn(List.of(newest, popular, middling));

        PageResponse<PortfolioListItemResponse> first = service.search(
                new PortfolioSearchFilter(null, null, null, null, null), "mostReferenced", false, 0, 2);
        PageResponse<PortfolioListItemResponse> second = service.search(
                new PortfolioSearchFilter(null, null, null, null, null), "mostReferenced", false, 1, 2);
        PageResponse<PortfolioListItemResponse> leastFirst = service.search(
                new PortfolioSearchFilter(null, null, null, null, null), "mostReferenced", true, 0, 5);

        assertThat(first.content()).extracting(PortfolioListItemResponse::id).containsExactly(2L, 1L);
        assertThat(first.totalElements()).isEqualTo(3);
        assertThat(first.totalPages()).isEqualTo(2);
        assertThat(first.last()).isFalse();
        assertThat(second.content()).extracting(PortfolioListItemResponse::id).containsExactly(3L);
        assertThat(second.last()).isTrue();
        assertThat(leastFirst.content()).extracting(PortfolioListItemResponse::id).containsExactly(3L, 1L, 2L);
    }

    // --- stats and styles -----------------------------------------------------------------------------

    private PortfolioItem statItem(long id, Category category, PortfolioStatus status, String price, String... tags) {
        PortfolioItem item = PortfolioItem.builder().id(id).title("Item " + id).professional(owner).category(category).status(status).build();
        for (int i = 0; i < tags.length; i++) {
            item.getStyleTags().add(PortfolioItemStyleTag.builder().portfolioItem(item).tag(tags[i]).sortOrder(i).build());
        }
        if (price != null) {
            item.setInteriorDesignDetails(InteriorDesignDetails.builder().portfolioItem(item).priceEstimate(new BigDecimal(price)).build());
        }
        return item;
    }

    @Test
    void statsSummariseItemsCategoriesPriceTopStyleAndReferences() {
        Category bedroom = Category.builder().id(9L).name("Bedroom").build();
        when(portfolioItemRepository.findAllByOrderByIdDesc()).thenReturn(List.of(
                statItem(4, kitchen, PortfolioStatus.DRAFT, "215000", "Warm Minimal", "Contemporary"),
                statItem(3, bedroom, PortfolioStatus.ACTIVE, "390000", "Modern Classic"),
                statItem(2, kitchen, PortfolioStatus.ACTIVE, "640000", "warm minimal"),
                statItem(1, bedroom, PortfolioStatus.ACTIVE, null)));
        when(bookingRepository.countByPortfolioItemIsNotNullAndStatusIn(anyCollection())).thenReturn(3L);
        when(bookingRepository.referencedPortfolioItemIds()).thenReturn(List.of(2L, 3L));

        PortfolioStatsResponse stats = service.stats();

        assertThat(stats.totalItems()).isEqualTo(4);
        assertThat(stats.categoryCount()).isEqualTo(2);
        assertThat(stats.activeBookingRefs()).isEqualTo(3);
        assertThat(stats.protectedItemCount()).isEqualTo(2);
        assertThat(stats.avgPriceEstimate()).as("only items with a price count").isEqualByComparingTo("415000");
        assertThat(stats.topStyle().name()).as("labels are counted ignoring case").isEqualTo("Warm Minimal");
        assertThat(stats.topStyle().count()).isEqualTo(2);
        assertThat(stats.byCategory()).extracting(PortfolioStatsResponse.CategoryCount::name).containsExactlyInAnyOrder("Kitchen", "Bedroom");
        assertThat(stats.byCategory()).allSatisfy(c -> assertThat(c.count()).isEqualTo(2));
        assertThat(stats.byStatus()).containsEntry(PortfolioStatus.ACTIVE, 3L).containsEntry(PortfolioStatus.DRAFT, 1L);
    }

    @Test
    void statsOnAnEmptyCatalogueHaveNoAverageOrTopStyle() {
        when(portfolioItemRepository.findAllByOrderByIdDesc()).thenReturn(List.of());

        PortfolioStatsResponse stats = service.stats();

        assertThat(stats.totalItems()).isZero();
        assertThat(stats.avgPriceEstimate()).isNull();
        assertThat(stats.topStyle()).isNull();
        assertThat(stats.byStatus()).containsEntry(PortfolioStatus.ACTIVE, 0L).containsEntry(PortfolioStatus.DRAFT, 0L);
    }

    @Test
    void stylesListUsedOnesByPopularityThenUnusedSuggestionsWithZero() {
        when(portfolioItemRepository.findAllByOrderByIdDesc()).thenReturn(List.of(
                statItem(1, kitchen, PortfolioStatus.ACTIVE, null, "Japandi", "Custom Look"),
                statItem(2, kitchen, PortfolioStatus.ACTIVE, null, "japandi")));

        List<PortfolioStatsResponse.StyleCount> styles = service.styles();

        assertThat(styles.get(0)).isEqualTo(new PortfolioStatsResponse.StyleCount("Japandi", 2));
        assertThat(styles.get(1)).isEqualTo(new PortfolioStatsResponse.StyleCount("Custom Look", 1));
        assertThat(styles).extracting(PortfolioStatsResponse.StyleCount::name)
                .contains("Modern Minimal", "Warm Minimal", "Scandinavian")
                .doesNotHaveDuplicates();
        assertThat(styles.stream().filter(s -> s.name().equals("Modern Minimal")).findFirst().orElseThrow().count()).isZero();
    }

    @Test
    void theDetailShowsHowManyBookingsReferenceTheItem() {
        PortfolioItem item = existing(40L, "Referenced", PortfolioStatus.ACTIVE);
        referenced(40L, 4, 1);

        PortfolioItemResponse detail = service.getById(40L);

        assertThat(detail.bookingRefCount()).isEqualTo(4);
        assertThat(detail.activeBookingRefCount()).isEqualTo(1);
        assertThat(detail.professionalName()).isEqualTo("Owner Pro");
        verify(bookingRepository).referenceCountsForPortfolioItems(List.of(40L),
                java.util.Set.of(BookingStatus.PENDING_ASSIGNMENT, BookingStatus.PENDING, BookingStatus.CONFIRMED));
    }

    // --- professional-authored items stay under Velora's curation ----------------------------------

    @Test
    void aProfessionalsNewItemStartsAsADraftWhateverTheyAskFor() {
        service.create(3L, new SavePortfolioItemRequest("Mine", null, 8L, null, null, null, PortfolioStatus.ACTIVE,
                null, null, null, null, null, null, null, null, 1, "Velora Verified", null));

        PortfolioItem item = savedItem();
        assertThat(item.getStatus()).as("only an admin publishes").isEqualTo(PortfolioStatus.DRAFT);
        assertThat(item.getBadge()).as("badge is admin-controlled").isNull();
        assertThat(item.getDisplayOrder()).as("display order is admin-controlled").isNull();
    }

    @Test
    void aProfessionalCannotPublishOrBadgeAnExistingItemByUpdatingIt() {
        PortfolioItem existing = PortfolioItem.builder().id(60L).professional(owner).status(PortfolioStatus.DRAFT)
                .badge("Admin badge").displayOrder(4).build();
        when(portfolioItemRepository.findById(60L)).thenReturn(Optional.of(existing));

        service.update(3L, 60L, new SavePortfolioItemRequest("Mine", null, 8L, null, null, null, PortfolioStatus.ACTIVE,
                null, null, null, null, null, null, null, null, 9, "Fake badge", null));

        assertThat(existing.getStatus()).isEqualTo(PortfolioStatus.DRAFT);
        assertThat(existing.getBadge()).isEqualTo("Admin badge");
        assertThat(existing.getDisplayOrder()).isEqualTo(4);
    }

    @Test
    void aProfessionalWhoIsNotApprovedCannotAuthorItems() {
        for (com.velora.backend.entity.professional.ProfessionalApprovalStatus status : new com.velora.backend.entity.professional.ProfessionalApprovalStatus[]{
                com.velora.backend.entity.professional.ProfessionalApprovalStatus.PENDING,
                com.velora.backend.entity.professional.ProfessionalApprovalStatus.REJECTED,
                com.velora.backend.entity.professional.ProfessionalApprovalStatus.SUSPENDED}) {
            owner.setProfessionalProfile(com.velora.backend.entity.professional.ProfessionalProfile.builder()
                    .approvalStatus(status).build());

            assertThatThrownBy(() -> service.create(3L, new SavePortfolioItemRequest("X", null, 8L, null, null, null)))
                    .as(status.name()).isInstanceOf(com.velora.backend.exception.UnauthorizedActionException.class);
        }
        owner.setProfessionalProfile(null);
    }
}
