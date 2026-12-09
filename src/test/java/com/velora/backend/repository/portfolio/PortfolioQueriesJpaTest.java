package com.velora.backend.repository.portfolio;

import com.velora.backend.config.JpaAuditingConfig;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.entity.portfolio.InteriorDesignDetails;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.PortfolioItemImage;
import com.velora.backend.entity.portfolio.PortfolioItemStyleTag;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import com.velora.backend.entity.portfolio.ServiceGroup;
import com.velora.backend.entity.user.AuthProvider;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.repository.booking.BookingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The portfolio queries against a real (H2) schema: the service tests mock the repositories, so they cannot
 * catch a specification or an entity graph that does not parse, or one that returns an item twice.
 */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import(JpaAuditingConfig.class)
class PortfolioQueriesJpaTest {

    private static final Set<BookingStatus> OPEN =
            Set.of(BookingStatus.PENDING_ASSIGNMENT, BookingStatus.PENDING, BookingStatus.CONFIRMED);

    @Autowired private TestEntityManager em;
    @Autowired private PortfolioItemRepository portfolioItemRepository;
    @Autowired private BookingRepository bookingRepository;

    private User owner;
    private User otherOwner;
    private User customer;
    private Category kitchen;
    private Category bedroom;

    @BeforeEach
    void setUp() {
        owner = user("owner@velora.test", Role.PROFESSIONAL);
        otherOwner = user("other@velora.test", Role.PROFESSIONAL);
        customer = user("customer@velora.test", Role.CUSTOMER);
        kitchen = em.persist(Category.builder().name("Kitchen").serviceGroup(ServiceGroup.HOME_PROJECT).build());
        bedroom = em.persist(Category.builder().name("Bedroom").serviceGroup(ServiceGroup.HOME_PROJECT).build());
    }

    private User user(String email, Role role) {
        return em.persist(User.builder().email(email).passwordHash("x").fullName(email).role(role)
                .authProvider(AuthProvider.LOCAL).build());
    }

    private PortfolioItem item(String title, User professional, Category category, PortfolioStatus status,
                               String price, String... tags) {
        PortfolioItem item = PortfolioItem.builder().title(title).description("desc of " + title)
                .professional(professional).category(category).status(status).build();
        for (int i = 0; i < tags.length; i++) {
            item.getStyleTags().add(PortfolioItemStyleTag.builder().portfolioItem(item).tag(tags[i]).sortOrder(i).build());
        }
        item.getImages().add(PortfolioItemImage.builder().portfolioItem(item).imageUrl("https://img/" + title).sortOrder(0).build());
        item.setCoverImageUrl("https://img/" + title);
        if (price != null || tags.length > 0) {
            item.setInteriorDesignDetails(InteriorDesignDetails.builder().portfolioItem(item)
                    .styleTag(tags.length > 0 ? tags[0] : null)
                    .priceEstimate(price == null ? null : new BigDecimal(price)).build());
        }
        em.persist(item);
        return item;
    }

    private Booking bookingOn(PortfolioItem item, BookingStatus status) {
        return em.persist(Booking.builder().customer(customer).professional(owner).portfolioItem(item)
                .requestType(RequestType.FULL_HOME_PROJECT).status(status).scheduledAt(Instant.now()).build());
    }

    private List<String> titles(Specification<PortfolioItem> spec) {
        em.flush();
        em.clear();
        return portfolioItemRepository.findAll(spec, PageRequest.of(0, 50, Sort.by("title"))).map(PortfolioItem::getTitle).getContent();
    }

    // --- specifications --------------------------------------------------------------------------

    @Test
    void anyOfTheRequestedStylesMatchesIgnoringCaseAndAnItemIsNeverReturnedTwice() {
        item("Serene Living", owner, bedroom, PortfolioStatus.ACTIVE, "485000", "Japandi", "Warm Minimal");
        item("Walnut Suite", owner, bedroom, PortfolioStatus.ACTIVE, "390000", "Modern Classic");
        item("Plain Paint", owner, bedroom, PortfolioStatus.ACTIVE, null);

        assertThat(titles(PortfolioItemSpecifications.hasAnyStyle(List.of("JAPANDI", "warm minimal"))))
                .as("two labels match the same item: one row").containsExactly("Serene Living");
        assertThat(titles(PortfolioItemSpecifications.hasAnyStyle(List.of("Japandi", "Modern Classic"))))
                .containsExactly("Serene Living", "Walnut Suite");
        assertThat(titles(PortfolioItemSpecifications.hasAnyStyle(List.of()))).hasSize(3);
        assertThat(titles(PortfolioItemSpecifications.hasAnyStyle(null))).hasSize(3);
    }

    @Test
    void searchFindsATitleADescriptionAStyleLabelAndAReference() {
        PortfolioItem japandi = item("Serene Living", owner, bedroom, PortfolioStatus.ACTIVE, "485000", "Japandi");
        item("Walnut Suite", owner, bedroom, PortfolioStatus.ACTIVE, "390000", "Modern Classic");

        assertThat(titles(PortfolioItemSpecifications.matchesSearch("walnut"))).containsExactly("Walnut Suite");
        assertThat(titles(PortfolioItemSpecifications.matchesSearch("DESC OF SERENE"))).containsExactly("Serene Living");
        assertThat(titles(PortfolioItemSpecifications.matchesSearch("japandi"))).containsExactly("Serene Living");
        assertThat(titles(PortfolioItemSpecifications.matchesSearch("PRT-" + japandi.getId()))).containsExactly("Serene Living");
        assertThat(titles(PortfolioItemSpecifications.matchesSearch(String.valueOf(japandi.getId())))).contains("Serene Living");
        assertThat(titles(PortfolioItemSpecifications.matchesSearch("nothing here"))).isEmpty();
    }

    @Test
    void statusCategoryAndProfessionalFiltersCombine() {
        item("Draft Kitchen", owner, kitchen, PortfolioStatus.DRAFT, "100", "Japandi");
        item("Live Kitchen", owner, kitchen, PortfolioStatus.ACTIVE, "200", "Japandi");
        item("Live Bedroom", otherOwner, bedroom, PortfolioStatus.ACTIVE, "300", "Japandi");

        assertThat(titles(PortfolioItemSpecifications.hasStatus(PortfolioStatus.DRAFT))).containsExactly("Draft Kitchen");
        assertThat(titles(Specification.where(PortfolioItemSpecifications.hasCategory(kitchen.getId()))
                .and(PortfolioItemSpecifications.hasStatus(PortfolioStatus.ACTIVE)))).containsExactly("Live Kitchen");
        assertThat(titles(PortfolioItemSpecifications.hasProfessional(otherOwner.getId()))).containsExactly("Live Bedroom");
    }

    @Test
    void thePagedGraphQuerySortsByPriceAcrossTheJoinedSatelliteAndCountsEveryRow() {
        item("Cheap", owner, kitchen, PortfolioStatus.ACTIVE, "100", "A");
        item("Dear", owner, kitchen, PortfolioStatus.ACTIVE, "900", "A", "B");
        item("Mid", owner, kitchen, PortfolioStatus.ACTIVE, "500", "B");
        em.flush();
        em.clear();

        var page = portfolioItemRepository.findAll(PortfolioItemSpecifications.hasAnyStyle(List.of("a", "b")),
                PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "interiorDesignDetails.priceEstimate")));

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.map(PortfolioItem::getTitle).getContent()).containsExactly("Dear", "Mid");
        PortfolioItem first = page.getContent().get(0);
        assertThat(first.getStyleTags()).extracting(PortfolioItemStyleTag::getTag).containsExactly("A", "B");
        assertThat(first.getProfessional().getEmail()).isEqualTo("owner@velora.test");
    }

    // --- matching evidence and references ------------------------------------------------------------

    @Test
    void matchingEvidenceCountsOnlyActiveItemsAndAnyOfTheItemsTags() {
        item("Draft Japandi", owner, kitchen, PortfolioStatus.DRAFT, "100", "Japandi");
        item("Live", owner, kitchen, PortfolioStatus.ACTIVE, "200", "Warm Minimal", "Japandi");
        em.flush();
        em.clear();

        assertThat(portfolioItemRepository.countByProfessionalIdAndStatusAndStyleTagsTagIgnoreCase(
                owner.getId(), PortfolioStatus.ACTIVE, "JAPANDI")).as("the live item's second tag counts").isEqualTo(1);
        assertThat(portfolioItemRepository.countByProfessionalIdAndStatusAndStyleTagsTagIgnoreCase(
                owner.getId(), PortfolioStatus.DRAFT, "japandi")).isEqualTo(1);
        assertThat(portfolioItemRepository.countByProfessionalIdAndStatusAndCategoryIdIn(
                owner.getId(), PortfolioStatus.ACTIVE, List.of(kitchen.getId()))).isEqualTo(1);
        assertThat(portfolioItemRepository.countByProfessionalIdAndStatusAndCategoryIdIn(
                owner.getId(), PortfolioStatus.ACTIVE, List.of(bedroom.getId()))).isZero();
        assertThat(portfolioItemRepository.findByProfessionalIdAndStatus(owner.getId(), PortfolioStatus.ACTIVE))
                .extracting(PortfolioItem::getTitle).containsExactly("Live");
    }

    @Test
    void bookingReferenceCountsSplitAllFromOpenAndListProtectedItems() {
        PortfolioItem popular = item("Popular", owner, kitchen, PortfolioStatus.ACTIVE, "100", "A");
        PortfolioItem past = item("Only Past", owner, kitchen, PortfolioStatus.ACTIVE, "100", "A");
        item("Untouched", owner, kitchen, PortfolioStatus.ACTIVE, "100", "A");
        bookingOn(popular, BookingStatus.PENDING);
        bookingOn(popular, BookingStatus.CONFIRMED);
        bookingOn(popular, BookingStatus.COMPLETED);
        bookingOn(past, BookingStatus.CANCELLED);
        em.persist(Booking.builder().customer(customer).requestType(RequestType.FULL_HOME_PROJECT)
                .status(BookingStatus.PENDING_ASSIGNMENT).scheduledAt(Instant.now()).build());   // no portfolio item
        em.flush();

        var counts = bookingRepository.referenceCountsForPortfolioItems(List.of(popular.getId(), past.getId()), OPEN);

        assertThat(counts).hasSize(2);
        var popularCount = counts.stream().filter(c -> c.getPortfolioItemId().equals(popular.getId())).findFirst().orElseThrow();
        var pastCount = counts.stream().filter(c -> c.getPortfolioItemId().equals(past.getId())).findFirst().orElseThrow();
        assertThat(popularCount.getTotal()).isEqualTo(3);
        assertThat(popularCount.getOpen()).isEqualTo(2);
        assertThat(pastCount.getTotal()).isEqualTo(1);
        assertThat(pastCount.getOpen()).isZero();
        assertThat(bookingRepository.countByPortfolioItemIsNotNullAndStatusIn(OPEN)).isEqualTo(2);
        assertThat(bookingRepository.referencedPortfolioItemIds()).containsExactlyInAnyOrder(popular.getId(), past.getId());
    }

    // --- what the customer app reads ---------------------------------------------------------------------

    private Category child(String name, Category parent) {
        return em.persist(Category.builder().name(name).serviceGroup(ServiceGroup.HOME_PROJECT).parent(parent).build());
    }

    private List<String> customerSees(Specification<PortfolioItem> extra, Sort sort) {
        em.flush();
        em.clear();
        Specification<PortfolioItem> spec = Specification
                .where(PortfolioItemSpecifications.hasStatus(PortfolioStatus.ACTIVE))
                .and(PortfolioItemSpecifications.inVisibleCategory())
                .and(extra);
        return portfolioItemRepository.findAll(spec, PageRequest.of(0, 50, sort)).map(PortfolioItem::getTitle).getContent();
    }

    @Test
    void aCategoryFilterAlsoFindsDesignsFiledUnderItsSubcategories() {
        Category island = child("Island Kitchen", kitchen);
        item("Plain Kitchen", null, kitchen, PortfolioStatus.ACTIVE, "1", "A");
        item("Island Design", null, island, PortfolioStatus.ACTIVE, "2", "A");
        item("Bedroom Design", null, bedroom, PortfolioStatus.ACTIVE, "3", "A");

        assertThat(customerSees(PortfolioItemSpecifications.inCategoryFamily(kitchen.getId()), Sort.by("title")))
                .containsExactly("Island Design", "Plain Kitchen");
        assertThat(customerSees(PortfolioItemSpecifications.inCategoryFamily(island.getId()), Sort.by("title")))
                .containsExactly("Island Design");
        assertThat(customerSees(PortfolioItemSpecifications.inCategoryFamily(null), Sort.by("title"))).hasSize(3);
    }

    @Test
    void aHiddenCategoryOrAHiddenParentTakesItsDesignsOutOfTheCustomersView() {
        Category hiddenRoot = em.persist(Category.builder().name("Hidden Room").serviceGroup(ServiceGroup.HOME_PROJECT).active(false).build());
        Category underHidden = child("Under Hidden", hiddenRoot);
        Category hiddenChild = em.persist(Category.builder().name("Hidden Child").serviceGroup(ServiceGroup.HOME_PROJECT)
                .parent(kitchen).active(false).build());
        item("Visible", null, kitchen, PortfolioStatus.ACTIVE, "1", "A");
        item("In Hidden Room", null, hiddenRoot, PortfolioStatus.ACTIVE, "1", "A");
        item("Under Hidden Parent", null, underHidden, PortfolioStatus.ACTIVE, "1", "A");
        item("In Hidden Child", null, hiddenChild, PortfolioStatus.ACTIVE, "1", "A");
        item("Draft", null, kitchen, PortfolioStatus.DRAFT, "1", "A");

        assertThat(customerSees(null, Sort.by("title"))).containsExactly("Visible");
    }

    @Test
    void curatedOrderPutsOrderedDesignsFirstThenTheRestNewestFirstWithNullsLast() throws Exception {
        PortfolioItem second = item("Second", null, kitchen, PortfolioStatus.ACTIVE, "1", "A");
        second.setDisplayOrder(2);
        PortfolioItem first = item("First", null, kitchen, PortfolioStatus.ACTIVE, "1", "A");
        first.setDisplayOrder(1);
        PortfolioItem unorderedOlder = item("Unordered Older", null, kitchen, PortfolioStatus.ACTIVE, "1", "A");
        em.flush();
        Thread.sleep(15);   // a later created_at, so "newest first" has something to order by
        item("Unordered Newer", null, kitchen, PortfolioStatus.ACTIVE, "1", "A");

        Sort curated = Sort.by(Sort.Order.asc("curatedRank")).and(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));

        assertThat(customerSees(null, curated)).containsExactly("First", "Second", "Unordered Newer", "Unordered Older");
        assertThat(unorderedOlder.getId()).isNotNull();
    }

    @Test
    void textSearchFindsTitleDescriptionAndStyleButNotInternalIds() {
        PortfolioItem japandi = item("Calm Retreat", null, kitchen, PortfolioStatus.ACTIVE, "1", "Japandi");
        item("Other", null, kitchen, PortfolioStatus.ACTIVE, "1", "Industrial");

        assertThat(customerSees(PortfolioItemSpecifications.matchesText("retreat"), Sort.by("title"))).containsExactly("Calm Retreat");
        assertThat(customerSees(PortfolioItemSpecifications.matchesText("JAPANDI"), Sort.by("title"))).containsExactly("Calm Retreat");
        assertThat(customerSees(PortfolioItemSpecifications.matchesText("desc of other"), Sort.by("title"))).containsExactly("Other");
        assertThat(customerSees(PortfolioItemSpecifications.matchesText("PRT-" + japandi.getId()), Sort.by("title")))
                .as("a customer cannot look designs up by internal id").isEmpty();
    }

    @Test
    void anItemWithNoProfessionalIsStillListedFilteredAndCounted() {
        item("Credited", owner, kitchen, PortfolioStatus.ACTIVE, "100", "Japandi");
        item("Nobody's", null, kitchen, PortfolioStatus.ACTIVE, "200", "Japandi");
        em.flush();
        em.clear();

        var page = portfolioItemRepository.findAll(PortfolioItemSpecifications.hasAnyStyle(List.of("japandi")),
                PageRequest.of(0, 10, Sort.by("title")));

        assertThat(page.getTotalElements()).as("the graph must not drop rows that have no professional").isEqualTo(2);
        assertThat(page.map(PortfolioItem::getTitle).getContent()).containsExactly("Credited", "Nobody's");
        assertThat(page.getContent().get(1).getProfessional()).isNull();
        assertThat(titles(PortfolioItemSpecifications.hasProfessional(owner.getId()))).containsExactly("Credited");
        assertThat(portfolioItemRepository.findAllByOrderByIdDesc()).hasSize(2);
        assertThat(portfolioItemRepository.countByProfessionalIdAndStatusAndCategoryIdIn(
                owner.getId(), PortfolioStatus.ACTIVE, List.of(kitchen.getId()))).as("only the credited one counts for them").isEqualTo(1);
    }

    @Test
    void loadAllForStatsBringsEveryItemWithItsGalleryAndTags() {
        item("One", owner, kitchen, PortfolioStatus.ACTIVE, "100", "A", "B");
        item("Two", otherOwner, bedroom, PortfolioStatus.DRAFT, null);
        em.flush();
        em.clear();

        List<PortfolioItem> all = portfolioItemRepository.findAllByOrderByIdDesc();

        assertThat(all).extracting(PortfolioItem::getTitle).containsExactly("Two", "One");
        assertThat(all.get(1).getImages()).hasSize(1);
        assertThat(all.get(1).getStyleTags()).hasSize(2);
        assertThat(all.get(0).getInteriorDesignDetails()).isNull();
    }
}
