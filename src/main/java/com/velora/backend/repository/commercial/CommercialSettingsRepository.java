package com.velora.backend.repository.commercial;

import com.velora.backend.entity.commercial.CommercialSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommercialSettingsRepository extends JpaRepository<CommercialSettings, Short> {
}
