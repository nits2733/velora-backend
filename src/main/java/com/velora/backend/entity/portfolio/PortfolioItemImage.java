package com.velora.backend.entity.portfolio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One image in a portfolio item's gallery. The one with the lowest {@code sortOrder} is the cover. */
@Entity
@Table(name = "portfolio_item_images")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PortfolioItemImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "portfolio_item_id", nullable = false)
    private PortfolioItem portfolioItem;

    @Column(name = "image_url", nullable = false, length = 1000)
    private String imageUrl;

    /** Cloudinary public id of {@link #imageUrl}; null for legacy / external images. */
    @Column(name = "image_public_id", length = 500)
    private String imagePublicId;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
