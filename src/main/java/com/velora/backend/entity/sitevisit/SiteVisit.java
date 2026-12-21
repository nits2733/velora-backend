package com.velora.backend.entity.sitevisit;

import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * One visit to a customer's premises. Only {@link #scheduledAt}, the visitor's name and {@link #status} are ever
 * shown to the customer; everything else on this entity is internal (see SiteVisitMapper).
 */
@Entity
@Table(name = "site_visits")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SiteVisit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "visitor_id", nullable = false)
    private User visitor;

    @Column(name = "scheduled_at", nullable = false)
    private Instant scheduledAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SiteVisitStatus status;

    @Column(name = "customer_requirements", columnDefinition = "TEXT")
    private String customerRequirements;

    @Column(name = "inspection_report", columnDefinition = "TEXT")
    private String inspectionReport;

    /** Internal note from the visitor to whoever prepares the estimate and quotation. */
    @Column(name = "technical_handoff", columnDefinition = "TEXT")
    private String technicalHandoff;

    @Column(name = "cancellation_reason", length = 300)
    private String cancellationReason;

    @Column(name = "completed_at")
    private Instant completedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "siteVisit", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    @Builder.Default
    private List<SiteVisitMeasurement> measurements = new ArrayList<>();

    @OneToMany(mappedBy = "siteVisit", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    @Builder.Default
    private List<SiteVisitMedia> media = new ArrayList<>();
}
