package com.velora.backend.entity.project;

import com.velora.backend.entity.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The customer-facing progress update, written directly by Admin on a project: a short summary, an optional progress
 * label and up to a few photographs. It carries only what Admin chose to show the customer.
 * <p>
 * {@code report_id} is a leftover column from the removed daily-report workflow; it is kept nullable in the database
 * so historical rows stay intact, and is not mapped here.
 */
@Entity
@Table(name = "customer_updates")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CustomerUpdate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;
    @Column(name = "update_date", nullable = false)
    private LocalDate updateDate;
    @Column(nullable = false, length = 2000)
    private String summary;
    @Column(name = "progress_label", length = 60)
    private String progressLabel;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    @Builder.Default
    private UpdateStatus status = UpdateStatus.DRAFT;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "published_by")
    private User publishedBy;
    @Column(name = "published_at")
    private Instant publishedAt;
    @ElementCollection
    @CollectionTable(name = "progress_update_photos", joinColumns = @JoinColumn(name = "update_id"))
    @OrderColumn(name = "position")
    @Builder.Default
    private List<UpdatePhoto> photos = new ArrayList<>();
}
