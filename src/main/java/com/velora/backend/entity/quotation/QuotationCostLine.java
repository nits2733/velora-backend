package com.velora.backend.entity.quotation;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/** One INTERNAL cost line behind a quotation. Never exposed to customers. */
@Entity
@Table(name = "quotation_cost_lines")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuotationCostLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quotation_id", nullable = false)
    private Quotation quotation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private CostCategory category;

    @Column(nullable = false, length = 300)
    private String description;

    @Column(precision = 10, scale = 2)
    private BigDecimal quantity;

    @Column(length = 30)
    private String unit;

    @Column(name = "unit_cost", precision = 12, scale = 2)
    private BigDecimal unitCost;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    /** The estimate item this line was imported from, if any. */
    @Column(name = "source_estimate_item_id")
    private Long sourceEstimateItemId;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
