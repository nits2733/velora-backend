package com.velora.backend.repository.professional;

import com.velora.backend.entity.professional.AvailabilityStatus;
import com.velora.backend.entity.professional.ProfessionalApprovalStatus;
import com.velora.backend.entity.professional.ProfessionalProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface ProfessionalProfileRepository extends JpaRepository<ProfessionalProfile, Long>,
        JpaSpecificationExecutor<ProfessionalProfile> {
    Optional<ProfessionalProfile> findByUserId(Long userId);

    List<ProfessionalProfile> findByAvailabilityStatus(AvailabilityStatus status);

    /** Who can actually be recommended for a booking: available AND vetted by an admin. */
    List<ProfessionalProfile> findByAvailabilityStatusAndApprovalStatus(AvailabilityStatus availability,
                                                                         ProfessionalApprovalStatus approval);

    List<ProfessionalProfile> findByRatingCountGreaterThan(int ratingCount);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"user"})
    List<ProfessionalProfile> findByApprovalStatus(ProfessionalApprovalStatus approval);

}
