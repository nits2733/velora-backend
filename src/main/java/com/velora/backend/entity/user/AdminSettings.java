package com.velora.backend.entity.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Optional 1-to-1 satellite of an ADMIN {@link User}: display-only title/location and the two alert toggles that
 * actually change behaviour. A missing row means defaults (both alerts on).
 */
@Entity
@Table(name = "admin_settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminSettings {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "admin_title", length = 80)
    private String adminTitle;

    @Column(length = 100)
    private String location;

    @Builder.Default
    @Column(name = "notify_sla_alerts", nullable = false)
    private boolean notifySlaAlerts = true;

    @Builder.Default
    @Column(name = "notify_professional_signups", nullable = false)
    private boolean notifyProfessionalSignups = true;

    @Builder.Default
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
