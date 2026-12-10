package com.velora.backend.repository.user;

import com.velora.backend.entity.user.AdminSettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface AdminSettingsRepository extends JpaRepository<AdminSettings, Long> {

    /** Admins who switched the given alert off - everyone else (including admins with no row) still gets it. */
    List<AdminSettings> findByUserIdInAndNotifySlaAlertsFalse(Collection<Long> userIds);

    List<AdminSettings> findByUserIdInAndNotifyProfessionalSignupsFalse(Collection<Long> userIds);
}
