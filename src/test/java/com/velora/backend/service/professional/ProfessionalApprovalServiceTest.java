package com.velora.backend.service.professional;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static com.velora.backend.entity.professional.ProfessionalApprovalStatus.APPROVED;
import static com.velora.backend.entity.professional.ProfessionalApprovalStatus.PENDING;
import static com.velora.backend.entity.professional.ProfessionalApprovalStatus.REJECTED;
import static com.velora.backend.entity.professional.ProfessionalApprovalStatus.SUSPENDED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfessionalApprovalServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private ProfessionalProfileRepository professionalProfileRepository;
    @Mock private NotificationService notificationService;

    private ProfessionalApprovalService service;
    private final User pro = User.builder().id(7L).fullName("Asha Rao").role(Role.PROFESSIONAL).build();

    @BeforeEach
    void setUp() {
        service = new ProfessionalApprovalService(userRepository, professionalProfileRepository,
                new ProfessionalMapper(), notificationService);
    }

    private ProfessionalProfile profileIn(ProfessionalApprovalStatus status) {
        ProfessionalProfile profile = ProfessionalProfile.builder().user(pro).approvalStatus(status)
                .approvalNote(status == REJECTED || status == SUSPENDED ? "old reason" : null).build();
        lenient().when(userRepository.findById(7L)).thenReturn(Optional.of(pro));
        lenient().when(professionalProfileRepository.findByUserId(7L)).thenReturn(Optional.of(profile));
        lenient().when(professionalProfileRepository.save(any(ProfessionalProfile.class))).thenAnswer(inv -> inv.getArgument(0));
        return profile;
    }

    @Test
    void approvingAPendingProfessionalMakesThemAssignableAndTellsThem() {
        ProfessionalProfile profile = profileIn(PENDING);

        ProfessionalPublicProfileResponse response = service.decide(7L, APPROVED, null);

        assertThat(profile.getApprovalStatus()).isEqualTo(APPROVED);
        assertThat(profile.getApprovalNote()).isNull();
        assertThat(profile.getApprovalReviewedAt()).isNotNull();
        assertThat(response.approvalStatus()).isEqualTo(APPROVED);
        verify(notificationService).create(eq(pro), eq(NotificationType.PROFESSIONAL_APPROVAL_UPDATED),
                eq("You're approved"), any(), eq(null));
    }

    @Test
    void rejectingNeedsAReasonAndTheProfessionalSeesIt() {
        ProfessionalProfile profile = profileIn(PENDING);

        assertThatThrownBy(() -> service.decide(7L, REJECTED, "   "))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("reason");
        assertThat(profile.getApprovalStatus()).isEqualTo(PENDING);

        service.decide(7L, REJECTED, "  Documents unclear ");

        assertThat(profile.getApprovalStatus()).isEqualTo(REJECTED);
        assertThat(profile.getApprovalNote()).isEqualTo("Documents unclear");
        verify(notificationService).create(eq(pro), eq(NotificationType.PROFESSIONAL_APPROVAL_UPDATED),
                eq("Application not approved"), eq("Your application was not approved. Reason: Documents unclear"), eq(null));
    }

    @Test
    void anApprovedProfessionalCanBeSuspendedWithAReason() {
        ProfessionalProfile profile = profileIn(APPROVED);

        service.decide(7L, SUSPENDED, "Repeated no-shows");

        assertThat(profile.getApprovalStatus()).isEqualTo(SUSPENDED);
        assertThat(profile.getApprovalNote()).isEqualTo("Repeated no-shows");
    }

    @Test
    void aRejectedOrSuspendedProfessionalCanBeReinstatedAndTheNoteIsCleared() {
        ProfessionalProfile rejected = profileIn(REJECTED);
        service.decide(7L, APPROVED, "ignored on approval");
        assertThat(rejected.getApprovalStatus()).isEqualTo(APPROVED);
        assertThat(rejected.getApprovalNote()).isNull();

        ProfessionalProfile suspended = profileIn(SUSPENDED);
        service.decide(7L, APPROVED, null);
        assertThat(suspended.getApprovalStatus()).isEqualTo(APPROVED);
    }

    @Test
    void movesTheStateMachineDoesNotAllowAreRefused() {
        profileIn(PENDING);
        assertThatThrownBy(() -> service.decide(7L, SUSPENDED, "x")).isInstanceOf(InvalidStateTransitionException.class);

        profileIn(APPROVED);
        assertThatThrownBy(() -> service.decide(7L, APPROVED, null)).isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> service.decide(7L, REJECTED, "x")).isInstanceOf(InvalidStateTransitionException.class);

        profileIn(REJECTED);
        assertThatThrownBy(() -> service.decide(7L, SUSPENDED, "x")).isInstanceOf(InvalidStateTransitionException.class);

        verify(notificationService, never()).create(any(), any(), any(), any(), any());
    }

    @Test
    void nobodyCanBeMovedBackToPending() {
        profileIn(APPROVED);

        assertThatThrownBy(() -> service.decide(7L, PENDING, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aMissingProfessionalOrAUserWhoIsNotOneIsNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());
        when(userRepository.findById(8L)).thenReturn(Optional.of(
                User.builder().id(8L).fullName("Cust").role(Role.CUSTOMER).build()));

        assertThatThrownBy(() -> service.decide(99L, APPROVED, null)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.decide(8L, APPROVED, null)).isInstanceOf(ResourceNotFoundException.class);
    }
}
