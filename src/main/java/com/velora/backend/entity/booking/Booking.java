package com.velora.backend.entity.booking;

import com.velora.backend.entity.user.User;
import com.velora.backend.entity.portfolio.PortfolioItem;
import com.velora.backend.entity.portfolio.Category;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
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
import java.util.List;

@Entity
@Table(name = "bookings")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "professional_id")
    private User professional;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "portfolio_item_id")
    private PortfolioItem portfolioItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false)
    private RequestType requestType;

    @Column(name = "preferred_style")
    private String preferredStyle;

    /** @deprecated superseded by {@link #budgetMin}/{@link #budgetMax}; kept for backward compatibility. */
    @Deprecated
    @Column(precision = 12, scale = 2)
    private BigDecimal budget;

    @Column(name = "budget_min", precision = 12, scale = 2)
    private BigDecimal budgetMin;

    @Column(name = "budget_max", precision = 12, scale = 2)
    private BigDecimal budgetMax;

    @Enumerated(EnumType.STRING)
    @Column(name = "preferred_timeline")
    private BookingTimeline preferredTimeline;

    private String location;

    @Column(name = "scheduled_at", nullable = false)
    private Instant scheduledAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BookingStatus status;

    @Column(length = 4000)
    private String notes;

    /** Set by the customer for a time-sensitive problem. Only orders the admin queue and flags the request: it promises no response time. */
    @Builder.Default
    @Column(nullable = false)
    private boolean urgent = false;

    /** Optional, written by the customer when cancelling. Never shown to the assigned professional. */
    @Column(name = "cancellation_reason", length = 300)
    private String cancellationReason;

    /** Normalized from the address (or sent by the app); null when unknown. See CityResolver. */
    @Column(length = 80)
    private String city;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancellation_reason_code", length = 30)
    private CancellationReasonCode cancellationReasonCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancelled_by", length = 20)
    private CancelledBy cancelledBy;


    /** When the "urgent request is overdue" alert went out; null until then. Keeps the sweeper from alerting twice. */
    @Column(name = "sla_alert_sent_at")
    private Instant slaAlertSentAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;


    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "booking", fetch = FetchType.LAZY)
    @OrderBy("createdAt ASC")
    @Builder.Default
    private List<BookingInspirationImage> inspirationImages = new java.util.ArrayList<>();
}
