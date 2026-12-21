package com.velora.backend.entity.report;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import com.velora.backend.entity.user.User;
import com.velora.backend.entity.project.Project;

/** The customer-facing update, written by Admin from an approved report. Carries only what Admin chose to show. */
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
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false, unique = true)
    private DailyReport report;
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
    @ManyToMany
    @JoinTable(name = "customer_update_photos", joinColumns = @JoinColumn(name = "update_id"), inverseJoinColumns = @JoinColumn(name = "media_id"))
    @OrderBy("id ASC")
    @Builder.Default
    private Set<DailyReportMedia> photos = new LinkedHashSet<>();
}
