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

/** One material in the design's material & finish inspector, in display order. */
@Entity
@Table(name = "portfolio_item_material_details")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PortfolioItemMaterialDetail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "portfolio_item_id", nullable = false)
    private PortfolioItem portfolioItem;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 60)
    private String finish;

    @Column(length = 300)
    private String description;

    @Column(length = 150)
    private String suitability;

    @Column(length = 150)
    private String alternative;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
