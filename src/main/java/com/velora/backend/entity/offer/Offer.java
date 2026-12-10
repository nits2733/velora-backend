package com.velora.backend.entity.offer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "offers")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Offer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 40)
    private String eyebrow;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(length = 200)
    private String subtitle;

    /** Cloudinary URL, stored and returned exactly as sent. */
    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    /** Public id behind {@link #imageUrl}; null for external images, which are never destroyed. */
    @Column(name = "image_public_id", length = 500)
    private String imagePublicId;

    @Column(name = "cta_label", length = 40)
    private String ctaLabel;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    private OfferTargetType targetType;

    @Column(name = "target_value", length = 100)
    private String targetValue;

    /** Rupees; struck through in the app when {@link #price} is also set. */
    @Column(name = "original_price", precision = 10, scale = 2)
    private BigDecimal originalPrice;

    /** Rupees; the offer price. */
    @Column(precision = 10, scale = 2)
    private BigDecimal price;

    /** What the price is for, e.g. "Inspection fee". */
    @Column(name = "price_label", length = 40)
    private String priceLabel;

    /** Small print under the price, e.g. "100% waived once you approve the quote". */
    @Column(length = 100)
    private String footnote;


    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    @Builder.Default
    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 0;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public OfferStatus statusAt(Instant now) {
        if (!active) {
            return OfferStatus.OFF;
        }
        if (endsAt != null && !endsAt.isAfter(now)) {
            return OfferStatus.EXPIRED;
        }
        if (startsAt != null && startsAt.isAfter(now)) {
            return OfferStatus.SCHEDULED;
        }
        return OfferStatus.LIVE;
    }
}
