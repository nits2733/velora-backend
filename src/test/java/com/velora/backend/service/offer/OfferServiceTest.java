package com.velora.backend.service.offer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.velora.backend.dto.offer.AdminOfferResponse;
import com.velora.backend.dto.offer.OfferPatch;
import com.velora.backend.dto.offer.OfferRequest;
import com.velora.backend.entity.offer.Offer;
import com.velora.backend.entity.offer.OfferStatus;
import com.velora.backend.entity.offer.OfferTargetType;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.offer.OfferRepository;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.service.media.CloudinaryAssetResolver;
import com.velora.backend.service.media.CloudinaryCleanupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
class OfferServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
    private static final String IMG = "https://res.cloudinary.com/demo/image/upload/v1/velora/offers/summer.jpg";
    private static final String ID = "velora/offers/summer";

    @Mock private OfferRepository offerRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private CloudinaryAssetResolver assetResolver;
    @Mock private CloudinaryCleanupService cleanupService;
    private OfferService service;

    @BeforeEach
    void setUp() {
        service = new OfferService(offerRepository, categoryRepository, assetResolver, cleanupService);
    }

    private static OfferRequest req(String title, OfferTargetType type, String value) {
        return new OfferRequest("LIMITED OFFER", title, "sub", null, null, "Claim offer", type, value, null, null, null, null);
    }

    private void saveEchoes() {
        when(offerRepository.save(any(Offer.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void createsAnOfferWithDefaults() {
        saveEchoes();

        AdminOfferResponse r = service.create(req("  20% off painting ", OfferTargetType.SERVICES, null));

        assertThat(r.title()).isEqualTo("20% off painting");
        assertThat(r.active()).isTrue();
        assertThat(r.sortOrder()).isZero();
        assertThat(r.status()).isEqualTo(OfferStatus.LIVE);
    }

    @Test
    void rejectsAMissingOrBlankTitle() {
        assertThatThrownBy(() -> service.create(req(null, OfferTargetType.NONE, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("title");
        assertThatThrownBy(() -> service.create(req("   ", OfferTargetType.NONE, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("title");
        verify(offerRepository, never()).save(any());
    }

    @Test
    void rejectsTooLongFieldsAndAMissingTargetType() {
        assertThatThrownBy(() -> service.create(req("x".repeat(121), OfferTargetType.NONE, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("120");
        assertThatThrownBy(() -> service.create(req("ok", null, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("targetType");
    }

    @Test
    void rejectsAnEndBeforeOrEqualToTheStart() {
        Instant start = NOW;
        OfferRequest same = new OfferRequest(null, "t", null, null, null, null, OfferTargetType.NONE, null, start, start, null, null);
        OfferRequest before = new OfferRequest(null, "t", null, null, null, null, OfferTargetType.NONE, null, start, start.minusSeconds(1), null, null);

        assertThatThrownBy(() -> service.create(same)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("endsAt");
        assertThatThrownBy(() -> service.create(before)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("endsAt");
    }

    @Test
    void serviceAndCategoryTargetsNeedAnExistingActiveCategory() {
        assertThatThrownBy(() -> service.create(req("t", OfferTargetType.SERVICE, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("required");
        assertThatThrownBy(() -> service.create(req("t", OfferTargetType.CATEGORY, "abc")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("category id");
        when(categoryRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(req("t", OfferTargetType.SERVICE, "99")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not an existing");
        when(categoryRepository.findById(5L)).thenReturn(Optional.of(Category.builder().id(5L).active(false).build()));
        assertThatThrownBy(() -> service.create(req("t", OfferTargetType.SERVICE, "5")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not active");
    }

    @Test
    void aValueOnATargetThatTakesNoneIsRejected() {
        for (OfferTargetType type : List.of(OfferTargetType.SERVICES, OfferTargetType.EXPLORE, OfferTargetType.NONE)) {
            assertThatThrownBy(() -> service.create(req("t", type, "3")))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("must be empty");
        }
    }

    @Test
    void anActiveCategoryTargetIsAccepted() {
        when(categoryRepository.findById(5L)).thenReturn(Optional.of(Category.builder().id(5L).active(true).build()));
        saveEchoes();

        assertThat(service.create(req("t", OfferTargetType.SERVICE, "5")).targetValue()).isEqualTo("5");
    }

    private static OfferRequest priced(String original, String price) {
        return new OfferRequest(null, "t", null, null, null, null, OfferTargetType.NONE, null, null, null, null, null,
                original == null ? null : new java.math.BigDecimal(original), price == null ? null : new java.math.BigDecimal(price),
                "Inspection fee", "100% waived once you approve the quote");
    }

    @Test
    void storesThePriceBlock() {
        saveEchoes();

        AdminOfferResponse r = service.create(priced("1499", "499"));

        assertThat(r.originalPrice()).isEqualByComparingTo("1499");
        assertThat(r.price()).isEqualByComparingTo("499");
        assertThat(r.priceLabel()).isEqualTo("Inspection fee");
        assertThat(r.footnote()).isEqualTo("100% waived once you approve the quote");
    }

    @Test
    void aPriceAloneIsFineButTheRulesAreEnforced() {
        saveEchoes();
        assertThat(service.create(priced(null, "499")).price()).isEqualByComparingTo("499");

        assertThatThrownBy(() -> service.create(priced("1499", null))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("needs a price");
        assertThatThrownBy(() -> service.create(priced("499", "499"))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("lower than");
        assertThatThrownBy(() -> service.create(priced("499", "1499"))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("lower than");
        assertThatThrownBy(() -> service.create(priced(null, "-1"))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("between");
        assertThatThrownBy(() -> service.create(priced(null, "100000000"))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("between");
        assertThatThrownBy(() -> service.create(priced(null, "499.999"))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("decimal");
    }

    @Test
    void tooLongPriceLabelOrFootnoteIsRejected() {
        OfferRequest longLabel = new OfferRequest(null, "t", null, null, null, null, OfferTargetType.NONE, null, null, null,
                null, null, null, null, "x".repeat(41), null);
        OfferRequest longNote = new OfferRequest(null, "t", null, null, null, null, OfferTargetType.NONE, null, null, null,
                null, null, null, null, null, "x".repeat(101));
        assertThatThrownBy(() -> service.create(longLabel)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("priceLabel");
        assertThatThrownBy(() -> service.create(longNote)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("footnote");
    }

    @Test
    void updateCanClearThePriceBlockAndChecksTheMergedResult() throws Exception {
        Offer offer = existing();
        offer.setOriginalPrice(new java.math.BigDecimal("1499"));
        offer.setPrice(new java.math.BigDecimal("499"));
        when(offerRepository.findById(1L)).thenReturn(Optional.of(offer));
        saveEchoes();

        // lowering only the price keeps the original price and is checked against it
        assertThatThrownBy(() -> service.update(1L, patch("{\"price\":1500}"))).isInstanceOf(IllegalArgumentException.class);
        assertThat(service.update(1L, patch("{\"price\":299}")).originalPrice()).isEqualByComparingTo("1499");

        AdminOfferResponse cleared = service.update(1L, patch("{\"originalPrice\":null,\"price\":null}"));
        assertThat(cleared.originalPrice()).isNull();
        assertThat(cleared.price()).isNull();
    }

    @Test
    void createStoresTheImageUrlExactlyAndMarksItAttached() {

        when(assetResolver.resolve(IMG, null)).thenReturn(ID);
        saveEchoes();
        OfferRequest r = new OfferRequest(null, "t", null, IMG, null, null, OfferTargetType.NONE, null, null, null, null, null);

        AdminOfferResponse out = service.create(r);

        assertThat(out.imageUrl()).isEqualTo(IMG);
        assertThat(out.imagePublicId()).isEqualTo(ID);
        verify(cleanupService).markAttached(List.of(ID));
    }

    private Offer existing() {
        return Offer.builder().id(1L).eyebrow("OLD").title("Old title").subtitle("Old sub").imageUrl(IMG).imagePublicId(ID)
                .ctaLabel("Go").targetType(OfferTargetType.NONE).sortOrder(4).active(true).build();
    }

    private OfferPatch patch(String json) throws Exception {
        return OfferPatch.from(new ObjectMapper().findAndRegisterModules().readTree(json), new ObjectMapper().findAndRegisterModules());
    }

    @Test
    void updateKeepsOmittedFieldsAndClearsExplicitNulls() throws Exception {
        Offer offer = existing();
        when(offerRepository.findById(1L)).thenReturn(Optional.of(offer));
        saveEchoes();

        AdminOfferResponse out = service.update(1L, patch("{\"title\":\"New title\",\"subtitle\":null}"));

        assertThat(out.title()).isEqualTo("New title");
        assertThat(out.subtitle()).isNull();                    // explicit null clears
        assertThat(out.eyebrow()).isEqualTo("OLD");             // omitted keeps
        assertThat(out.ctaLabel()).isEqualTo("Go");
        assertThat(out.sortOrder()).isEqualTo(4);
        assertThat(out.imageUrl()).isEqualTo(IMG);              // image untouched when not mentioned
        verify(cleanupService, never()).enqueue(any());
    }

    @Test
    void clearingTheTitleOrBreakingTheRulesOnUpdateIsRejected() throws Exception {
        when(offerRepository.findById(1L)).thenReturn(Optional.of(existing()));

        assertThatThrownBy(() -> service.update(1L, patch("{\"title\":null}"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(1L, patch("{\"targetType\":\"SERVICE\"}")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("required");
        verify(offerRepository, never()).save(any());
    }

    @Test
    void replacingTheImageReleasesTheOldAssetAndClearingItDoesToo() throws Exception {
        Offer offer = existing();
        when(offerRepository.findById(1L)).thenReturn(Optional.of(offer));
        when(assetResolver.resolve("https://res.cloudinary.com/demo/image/upload/velora/offers/new.jpg", null))
                .thenReturn("velora/offers/new");
        saveEchoes();

        service.update(1L, patch("{\"imageUrl\":\"https://res.cloudinary.com/demo/image/upload/velora/offers/new.jpg\"}"));
        verify(cleanupService).enqueue(List.of(ID));
        verify(cleanupService).markAttached(List.of("velora/offers/new"));

        service.update(1L, patch("{\"imageUrl\":null}"));
        assertThat(offer.getImageUrl()).isNull();
        assertThat(offer.getImagePublicId()).isNull();
        verify(cleanupService).enqueue(List.of("velora/offers/new"));
    }

    @Test
    void deleteQueuesTheImageAndAMissingOfferIs404() {
        Offer offer = existing();
        when(offerRepository.findById(1L)).thenReturn(Optional.of(offer));
        service.delete(1L);
        verify(offerRepository).delete(offer);
        verify(cleanupService).enqueue(List.of(ID));

        when(offerRepository.findById(2L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete(2L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void setActiveFlipsTheSwitch() {
        Offer offer = existing();
        when(offerRepository.findById(1L)).thenReturn(Optional.of(offer));
        saveEchoes();

        assertThat(service.setActive(1L, false).status()).isEqualTo(OfferStatus.OFF);
        assertThat(service.setActive(1L, true).active()).isTrue();
    }

    @Test
    void statusIsOffThenExpiredThenScheduledThenLive() {
        Offer o = existing();
        o.setStartsAt(NOW.plusSeconds(60));
        assertThat(o.statusAt(NOW)).isEqualTo(OfferStatus.SCHEDULED);
        o.setStartsAt(NOW.minusSeconds(60));
        o.setEndsAt(NOW.plusSeconds(60));
        assertThat(o.statusAt(NOW)).isEqualTo(OfferStatus.LIVE);
        o.setEndsAt(NOW);                                       // ends_at is exclusive
        assertThat(o.statusAt(NOW)).isEqualTo(OfferStatus.EXPIRED);
        o.setActive(false);
        assertThat(o.statusAt(NOW)).isEqualTo(OfferStatus.OFF);  // off wins over expired
    }
}
