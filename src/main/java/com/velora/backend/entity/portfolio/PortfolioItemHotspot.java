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

import java.math.BigDecimal;

/** A pin on the cover photo; the lowest {@code sortOrder} is pin 1. */
@Entity
@Table(name = "portfolio_item_hotspots")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PortfolioItemHotspot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "portfolio_item_id", nullable = false)
    private PortfolioItem portfolioItem;

    @Column(nullable = false, precision = 5, scale = 4)
    private BigDecimal x;

    @Column(nullable = false, precision = 5, scale = 4)
    private BigDecimal y;

    @Column(nullable = false, length = 60)
    private String title;

    @Column(length = 240)
    private String body;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
