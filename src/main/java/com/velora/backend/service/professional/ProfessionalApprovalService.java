package com.velora.backend.service.professional;

import com.velora.backend.aspect.Audited;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.dto.professional.ProfessionalPublicProfileResponse;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.professional.ProfessionalApprovalStatus;
import com.velora.backend.entity.professional.ProfessionalProfile;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.mapper.professional.ProfessionalMapper;
import com.velora.backend.repository.professional.ProfessionalProfileRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.service.notification.NotificationService;
import com.velora.backend.util.Text;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static com.velora.backend.entity.professional.ProfessionalApprovalStatus.APPROVED;
import static com.velora.backend.entity.professional.ProfessionalApprovalStatus.PENDING;
import static com.velora.backend.entity.professional.ProfessionalApprovalStatus.REJECTED;
import static com.velora.backend.entity.professional.ProfessionalApprovalStatus.SUSPENDED;

/**
 * The admin's vetting of professionals. Sign-ups start {@code PENDING} and stay out of assignment until
 * approved. Allowed moves: PENDING to APPROVED or REJECTED, APPROVED to SUSPENDED, and a REJECTED or
 * SUSPENDED professional back to APPROVED. Suspending does not touch bookings already assigned - it only
 * stops new ones being offered.
 */
@Service
@RequiredArgsConstructor
public class ProfessionalApprovalService {

    private final UserRepository userRepository;
    private final ProfessionalProfileRepository professionalProfileRepository;
    private final ProfessionalMapper professionalMapper;
    private final NotificationService notificationService;

    @Transactional
    @Audited(action = AuditAction.PROFESSIONAL_APPROVAL, targetType = "PROFESSIONAL", targetIdArg = 0, summary = "Set professional #{0} to {1}")
    public ProfessionalPublicProfileResponse decide(Long professionalId, ProfessionalApprovalStatus status, String reason) {
        User user = userRepository.findById(professionalId)
                .filter(candidate -> candidate.getRole() == Role.PROFESSIONAL)
                .orElseThrow(() -> new ResourceNotFoundException("Professional not found: " + professionalId));
        ProfessionalProfile profile = professionalProfileRepository.findByUserId(professionalId)
                .orElseThrow(() -> new ResourceNotFoundException("Professional profile not found: " + professionalId));

        if (status == PENDING) {
            throw new IllegalArgumentException("A professional cannot be moved back to PENDING");
        }
        String note = Text.trimToNull(reason);
        if ((status == REJECTED || status == SUSPENDED) && note == null) {
            throw new IllegalArgumentException("A reason is required to " + (status == REJECTED ? "reject" : "suspend")
                    + " a professional");
        }
        if (!isAllowed(profile.getApprovalStatus(), status)) {
            throw new InvalidStateTransitionException(
                    "Cannot move a professional from " + profile.getApprovalStatus() + " to " + status);
        }

        profile.setApprovalStatus(status);
        profile.setApprovalNote(status == APPROVED ? null : note);
        profile.setApprovalReviewedAt(Instant.now());
        profile = professionalProfileRepository.save(profile);

        notificationService.create(user, NotificationType.PROFESSIONAL_APPROVAL_UPDATED,
                title(status), body(status, note), null);
        return professionalMapper.toPublicProfileResponse(user, profile);
    }

    private static boolean isAllowed(ProfessionalApprovalStatus from, ProfessionalApprovalStatus to) {
        return switch (from) {
            case PENDING -> to == APPROVED || to == REJECTED;
            case APPROVED -> to == SUSPENDED;
            case REJECTED, SUSPENDED -> to == APPROVED;
        };
    }

    private static String title(ProfessionalApprovalStatus status) {
        return switch (status) {
            case APPROVED -> "You're approved";
            case REJECTED -> "Application not approved";
            case SUSPENDED -> "Account suspended";
            case PENDING -> "Account under review";
        };
    }

    private static String body(ProfessionalApprovalStatus status, String note) {
        return switch (status) {
            case APPROVED -> "Your account has been approved. You can now be assigned bookings.";
            case REJECTED -> "Your application was not approved. Reason: " + note;
            case SUSPENDED -> "Your account has been suspended. Reason: " + note;
            case PENDING -> "Your account is under review.";
        };
    }
}
