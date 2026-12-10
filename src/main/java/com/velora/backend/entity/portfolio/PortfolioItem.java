package com.velora.backend.entity.portfolio;

import com.velora.backend.entity.user.User;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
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
import java.util.ArrayList;
import java.util.List;

/**
 * A work sample a professional showcases - interior design concept, before/after
 * painting job, completed plumbing/electrical/carpentry work, etc. Generic across
 * every trade; anything specific to interior design lives in the optional
 * InteriorDesignDetails satellite instead of here.
 */
@Entity
@Table(name = "portfolio_items")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PortfolioItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    /** Optional: the professional this work is credited to. Null when it is not attributed to anyone. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "professional_id")
    private User professional;

    @Column(name = "cover_image_url", length = 1000)
    private String coverImageUrl;

    /** Cloudinary public id of the cover (the first gallery image); null for legacy / external images. */
    @Column(name = "cover_image_public_id", length = 500)
    private String coverImagePublicId;

    @OneToOne(mappedBy = "portfolioItem", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private InteriorDesignDetails interiorDesignDetails;

    /** ACTIVE showcases count when matching professionals; DRAFT is work in progress and is ignored. */
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PortfolioStatus status = PortfolioStatus.ACTIVE;

    /** Curated order in the customer app: lower first, items without one come after, newest first. */
    @Column(name = "display_order")
    private Integer displayOrder;

    /**
     * What the customer-facing list sorts by: the display order, with "no order" counting as last. Computed by the
     * database so the ordering is the same everywhere - sorting a nullable column leaves nulls first or last
     * depending on the database.
     */
    @org.hibernate.annotations.Formula("coalesce(display_order, 2147483647)")
    private int curatedRank;

    /** Short label drawn on the image in the customer app, e.g. "Spa Ensuite". */
    @Column(length = 40)
    private String badge;

    /** Cover width divided by height, so a grid can reserve the right space before the image loads. */
    @Column(name = "cover_aspect_ratio", precision = 6, scale = 3)
    private BigDecimal coverAspectRatio;

    /** The gallery, in display order. {@link #coverImageUrl} always mirrors the first one. */
    @Builder.Default
    @OneToMany(mappedBy = "portfolioItem", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private List<PortfolioItemImage> images = new ArrayList<>();

    /** Style labels, in order. The satellite's {@code styleTag} always mirrors the first one. */
    @Builder.Default
    @OneToMany(mappedBy = "portfolioItem", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private List<PortfolioItemStyleTag> styleTags = new ArrayList<>();

    /** Numbered pins on the cover photo, in order (the position is the pin number). Belong to {@code images[0]}. */
    @Builder.Default
    @OneToMany(mappedBy = "portfolioItem", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private List<PortfolioItemHotspot> hotspots = new ArrayList<>();

    /** The material & finish inspector entries, in order. */
    @Builder.Default
    @OneToMany(mappedBy = "portfolioItem", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private List<PortfolioItemMaterialDetail> materialDetails = new ArrayList<>();

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)

    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
