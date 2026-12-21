package com.velora.backend.dto.portfolio;

import com.velora.backend.entity.portfolio.PortfolioStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Used for both creating and replacing a portfolio item - an update is a full replacement, not a patch,
 * so every field is resent every time (the exception is {@code status}: left out, it keeps its current value,
 * or is ACTIVE on create).
 * <p>
 * Only {@code title} and {@code categoryId} are required: a painter or plumber has no style or price, and a DRAFT
 * is allowed to be incomplete. Whether an ACTIVE showcase must have images, a style and a price is a rule for
 * the form to enforce, not the API.
 * <p>
 * Images and styles come as lists ({@code images}, {@code styleTags}); the first of each is the cover / the
 * primary style. The older single-value fields {@code coverImageUrl} and {@code styleTag} still work for clients
 * that predate the lists: they are used only when the matching list is omitted, and are always kept in sync
 * with the first list entry. Supplying any of the style / price / project-detail fields attaches the item's
 * InteriorDesignDetails satellite; supplying none of them drops it.
 */
public record SavePortfolioItemRequest(
        @NotBlank @Size(max = 255) String title,
        @Size(max = 2000) String description,
        @NotNull Long categoryId,
        @Size(max = 1000) String coverImageUrl,
        @Size(max = 100) String styleTag,
        @DecimalMin("0") @jakarta.validation.constraints.Digits(integer = 10, fraction = 2) BigDecimal priceEstimate,
        PortfolioStatus status,
        @Size(max = 10) List<@NotBlank @Size(max = 1000) String> images,
        @Size(max = 10) List<@NotBlank @Size(max = 100) String> styleTags,
        @DecimalMin("0") @jakarta.validation.constraints.Digits(integer = 8, fraction = 2) BigDecimal areaSqft,
        @Size(max = 60) String projectDuration,
        @Size(max = 60) String roomSize,
        @DecimalMin("0") @jakarta.validation.constraints.Digits(integer = 10, fraction = 2) BigDecimal budgetMin,
        @DecimalMin("0") @jakarta.validation.constraints.Digits(integer = 10, fraction = 2) BigDecimal budgetMax,
        @Size(max = 2000) String materials,
        @Min(0) @Max(9999) Integer displayOrder,
        @Size(max = 40) String badge,
        @DecimalMin("0.1") @DecimalMax("10") BigDecimal coverAspectRatio,
        @Size(max = 10) List<@Size(max = 500) String> imagePublicIds,
        @Size(max = 8) List<@Valid DesignHotspot> hotspots,
        @Size(max = 12) List<@Valid MaterialDetail> materialDetails
) {

    /**
     * The shape before {@code hotspots} and {@code materialDetails}. On an update, those two keep their stored
     * value when omitted (null) and are cleared by an empty list - except that replacing the cover photo drops the
     * pins when none are sent, because they would sit on a different picture.
     */
    public SavePortfolioItemRequest(String title, String description, Long categoryId, String coverImageUrl,
                                    String styleTag, BigDecimal priceEstimate, PortfolioStatus status,
                                    List<String> images, List<String> styleTags, BigDecimal areaSqft,
                                    String projectDuration, String roomSize, BigDecimal budgetMin,
                                    BigDecimal budgetMax, String materials, Integer displayOrder, String badge,
                                    BigDecimal coverAspectRatio, List<String> imagePublicIds) {
        this(title, description, categoryId, coverImageUrl, styleTag, priceEstimate, status, images, styleTags,
                areaSqft, projectDuration, roomSize, budgetMin, budgetMax, materials, displayOrder, badge,
                coverAspectRatio, imagePublicIds, null, null);
    }

    /**
     * The shape before {@code imagePublicIds}. Optional on the wire: when omitted, each image's Cloudinary public
     * id is derived from its URL where that is safe, and legacy / external URLs simply have none.
     */
    public SavePortfolioItemRequest(String title, String description, Long categoryId, String coverImageUrl,
                                    String styleTag, BigDecimal priceEstimate, PortfolioStatus status,
                                    List<String> images, List<String> styleTags, BigDecimal areaSqft,
                                    String projectDuration, String roomSize, BigDecimal budgetMin,
                                    BigDecimal budgetMax, String materials, Integer displayOrder, String badge,
                                    BigDecimal coverAspectRatio) {
        this(title, description, categoryId, coverImageUrl, styleTag, priceEstimate, status, images, styleTags,
                areaSqft, projectDuration, roomSize, budgetMin, budgetMax, materials, displayOrder, badge,
                coverAspectRatio, null);
    }

    /** The shape before the customer-facing fields (order, badge, aspect ratio) existed. */
    public SavePortfolioItemRequest(String title, String description, Long categoryId, String coverImageUrl,
                                    String styleTag, BigDecimal priceEstimate, PortfolioStatus status,
                                    List<String> images, List<String> styleTags, BigDecimal areaSqft,
                                    String projectDuration, String roomSize, BigDecimal budgetMin,
                                    BigDecimal budgetMax, String materials) {
        this(title, description, categoryId, coverImageUrl, styleTag, priceEstimate, status, images, styleTags,
                areaSqft, projectDuration, roomSize, budgetMin, budgetMax, materials, null, null, null, null);
    }

    /** The shape every client used before galleries, tags, drafts and project details existed. */
    public SavePortfolioItemRequest(String title, String description, Long categoryId, String coverImageUrl,
                                    String styleTag, BigDecimal priceEstimate) {
        this(title, description, categoryId, coverImageUrl, styleTag, priceEstimate,
                null, null, null, null, null, null, null, null, null, null, null, null, null);
    }
}
