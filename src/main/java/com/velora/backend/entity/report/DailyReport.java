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

/** The supervisor's full INTERNAL record of a site day. Customers never receive it; see {@link CustomerUpdate}. */
@Entity
@Table(name = "daily_reports")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DailyReport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;
    @Column(name = "report_date", nullable = false)
    private LocalDate reportDate;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    @Builder.Default
    private ReportStatus status = ReportStatus.SUBMITTED;
    @Column(name = "todays_work", nullable = false, columnDefinition = "TEXT")
    private String todaysWork;
    @Column(name = "completion_percent")
    private Short completionPercent;
    @Column(name = "completion_note", length = 500)
    private String completionNote;
    @Column(name = "pending_work", columnDefinition = "TEXT")
    private String pendingWork;
    @Column(name = "material_requirements", columnDefinition = "TEXT")
    private String materialRequirements;
    @Column(name = "material_shortages", columnDefinition = "TEXT")
    private String materialShortages;
    @Column(columnDefinition = "TEXT")
    private String issues;
    @Column(name = "next_day_plan", columnDefinition = "TEXT")
    private String nextDayPlan;
    @Column(name = "cleanliness_note", length = 1000)
    private String cleanlinessNote;
    @Column(name = "safety_note", length = 1000)
    private String safetyNote;
    @Column(name = "material_quality_note", length = 1000)
    private String materialQualityNote;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submitted_by", nullable = false)
    private User submittedBy;
    @CreatedDate
    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "last_edited_by", nullable = false)
    private User lastEditedBy;
    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;
    @Column(name = "reviewed_at")
    private Instant reviewedAt;
    @Column(name = "review_note", length = 1000)
    private String reviewNote;
    @OneToMany(mappedBy = "report", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    @Builder.Default
    private List<DailyReportAttendance> attendance = new ArrayList<>();
    @OneToMany(mappedBy = "report", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    @Builder.Default
    private List<DailyReportMedia> media = new ArrayList<>();
}
