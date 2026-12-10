package com.velora.backend.service.offer;

import com.velora.backend.aspect.Audited;
import com.velora.backend.dto.offer.AdminOfferResponse;
import com.velora.backend.dto.offer.OfferPatch;
import com.velora.backend.dto.offer.OfferRequest;
import com.velora.backend.dto.offer.OfferResponse;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.offer.Offer;
import com.velora.backend.entity.offer.OfferTargetType;
import com.velora.backend.entity.portfolio.Category;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.offer.OfferRepository;
import com.velora.backend.repository.offer.OfferSpecifications;
import com.velora.backend.repository.portfolio.CategoryRepository;
import com.velora.backend.service.media.CloudinaryAssetResolver;
import com.velora.backend.service.media.CloudinaryCleanupService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OfferService {

    private static final Sort ORDER = Sort.by("sortOrder").ascending().and(Sort.by("id").ascending());

    private final OfferRepository offerRepository;
    private final CategoryRepository categoryRepository;
    private final CloudinaryAssetResolver assetResolver;
    private final CloudinaryCleanupService cleanupService;

    /** Public: live offers, lowest sort order first. Empty list when none. */
    @Transactional(readOnly = true)
    public List<OfferResponse> listActive() {
        return listActive(Instant.now());
    }

    List<OfferResponse> listActive(Instant now) {
        return offerRepository.findAll(OfferSpecifications.liveAt(now), ORDER).stream()
                .map(o -> new OfferResponse(o.getId(), o.getEyebrow(), o.getTitle(), o.getSubtitle(), o.getImageUrl(),
                        o.getCtaLabel(), o.getTargetType().name(), o.getTargetValue(), o.getEndsAt(),
                        o.getOriginalPrice(), o.getPrice(), o.getPriceLabel(), o.getFootnote()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AdminOfferResponse> listAll() {
        return listAll(Instant.now());
    }

    List<AdminOfferResponse> listAll(Instant now) {
        return offerRepository.findAll(ORDER).stream().map(o -> toAdmin(o, now)).toList();
    }

    @Audited(action = AuditAction.OFFER_SAVED, targetType = "OFFER", summary = "Created an offer")
    @Transactional
    public AdminOfferResponse create(OfferRequest request) {
        Offer offer = Offer.builder().build();
        apply(offer, OfferPatch.all(request));
        return toAdmin(offerRepository.save(offer), Instant.now());
    }

    @Audited(action = AuditAction.OFFER_SAVED, targetType = "OFFER", targetIdArg = 0, summary = "Updated offer #{0}")
    @Transactional
    public AdminOfferResponse update(Long id, OfferPatch patch) {
        Offer offer = find(id);
        apply(offer, patch);
        return toAdmin(offerRepository.save(offer), Instant.now());
    }

    @Audited(action = AuditAction.OFFER_VISIBILITY, targetType = "OFFER", targetIdArg = 0,
            summary = "Set offer #{0} active={1}")
    @Transactional
    public AdminOfferResponse setActive(Long id, boolean active) {
        Offer offer = find(id);
        offer.setActive(active);
        return toAdmin(offerRepository.save(offer), Instant.now());
    }

    @Audited(action = AuditAction.OFFER_DELETED, targetType = "OFFER", targetIdArg = 0, summary = "Deleted offer #{0}")
    @Transactional
    public void delete(Long id) {
        Offer offer = find(id);
        String image = offer.getImagePublicId();
        offerRepository.delete(offer);
        cleanupService.enqueue(image == null ? List.of() : List.of(image));
    }

    private Offer find(Long id) {
        return offerRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Offer not found: " + id));
    }

    /** Applies the fields present in the patch, then validates the whole offer; nothing is saved if it is invalid. */
    private void apply(Offer offer, OfferPatch patch) {
        OfferRequest r = patch.values();
        if (patch.has("eyebrow")) {
            offer.setEyebrow(text(r.eyebrow()));
        }
        if (patch.has("title")) {
            offer.setTitle(text(r.title()));
        }
        if (patch.has("subtitle")) {
            offer.setSubtitle(text(r.subtitle()));
        }
        if (patch.has("ctaLabel")) {
            offer.setCtaLabel(text(r.ctaLabel()));
        }
        if (patch.has("targetType")) {
            offer.setTargetType(r.targetType());
        }
        if (patch.has("targetValue")) {
            offer.setTargetValue(text(r.targetValue()));
        }
        if (patch.has("originalPrice")) {
            offer.setOriginalPrice(r.originalPrice());
        }
        if (patch.has("price")) {
            offer.setPrice(r.price());
        }
        if (patch.has("priceLabel")) {
            offer.setPriceLabel(text(r.priceLabel()));
        }
        if (patch.has("footnote")) {
            offer.setFootnote(text(r.footnote()));
        }
        if (patch.has("startsAt")) {
            offer.setStartsAt(r.startsAt());
        }
        if (patch.has("endsAt")) {
            offer.setEndsAt(r.endsAt());
        }
        if (patch.has("active") && r.active() != null) {
            offer.setActive(r.active());
        }
        if (patch.has("sortOrder") && r.sortOrder() != null) {
            offer.setSortOrder(r.sortOrder());
        }
        validate(offer);
        if (patch.has("imageUrl")) {
            replaceImage(offer, text(r.imageUrl()), r.imagePublicId());
        }
    }

    private void validate(Offer o) {
        require(o.getTitle() != null, "title is required");
        max("title", o.getTitle(), 120);
        max("eyebrow", o.getEyebrow(), 40);
        max("subtitle", o.getSubtitle(), 200);
        max("ctaLabel", o.getCtaLabel(), 40);
        max("priceLabel", o.getPriceLabel(), 40);
        max("footnote", o.getFootnote(), 100);
        validatePrices(o);
        require(o.getTargetType() != null, "targetType is required (SERVICES, SERVICE, CATEGORY, EXPLORE or NONE)");
        if (o.getStartsAt() != null && o.getEndsAt() != null) {
            require(o.getEndsAt().isAfter(o.getStartsAt()), "endsAt must be after startsAt");
        }
        OfferTargetType type = o.getTargetType();
        if (!type.needsValue()) {
            require(o.getTargetValue() == null, "targetValue must be empty for target type " + type);
            return;
        }
        require(o.getTargetValue() != null, "targetValue is required for target type " + type);
        Category category = categoryRepository.findById(parseId(o.getTargetValue()))
                .orElseThrow(() -> new IllegalArgumentException("targetValue " + o.getTargetValue()
                        + " is not an existing category"));
        require(category.isActive(), "the category " + o.getTargetValue() + " is not active");
    }

    private static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");

    private static void validatePrices(Offer o) {
        for (BigDecimal value : new BigDecimal[] {o.getOriginalPrice(), o.getPrice()}) {
            require(value == null || (value.signum() >= 0 && value.compareTo(MAX_PRICE) <= 0),
                    "prices must be between 0 and 99,999,999.99");
            require(value == null || value.scale() <= 2 || value.stripTrailingZeros().scale() <= 2,
                    "prices can have at most 2 decimal places");
        }
        require(o.getOriginalPrice() == null || o.getPrice() != null, "originalPrice needs a price");
        require(o.getOriginalPrice() == null || o.getPrice().compareTo(o.getOriginalPrice()) < 0,
                "price must be lower than originalPrice");
    }

    private static Long parseId(String value) {
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("targetValue must be a category id, got: " + value);
        }
    }

    /** Stores the URL exactly as sent; the old asset is released, the new one marked as attached. */
    private void replaceImage(Offer offer, String newUrl, String suppliedPublicId) {
        require(newUrl == null || newUrl.length() <= 1000, "imageUrl must be at most 1000 characters");
        String oldId = offer.getImagePublicId();
        String newId = newUrl == null ? null : assetResolver.resolve(newUrl, suppliedPublicId);
        offer.setImageUrl(newUrl);
        offer.setImagePublicId(newId);
        cleanupService.markAttached(newId == null ? List.of() : List.of(newId));
        if (oldId != null && !oldId.equals(newId)) {
            cleanupService.enqueue(List.of(oldId));
        }
    }

    private static AdminOfferResponse toAdmin(Offer o, Instant now) {
        return new AdminOfferResponse(o.getId(), o.getEyebrow(), o.getTitle(), o.getSubtitle(), o.getImageUrl(),
                o.getImagePublicId(), o.getCtaLabel(), o.getTargetType(), o.getTargetValue(), o.getOriginalPrice(),
                o.getPrice(), o.getPriceLabel(), o.getFootnote(), o.getStartsAt(),
                o.getEndsAt(), o.isActive(),
 o.getSortOrder(), o.statusAt(now), o.getCreatedAt(), o.getUpdatedAt());
    }

    private static String text(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static void max(String field, String value, int max) {
        require(value == null || value.length() <= max, field + " must be at most " + max + " characters");
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new IllegalArgumentException(message);
        }
    }
}
