package com.velora.backend.service.user;

import com.velora.backend.dto.user.AdminCustomerResponse;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceAdminCustomerTest {

    @Mock private UserRepository userRepository;
    @Mock private BookingRepository bookingRepository;
    @InjectMocks private UserService service;

    @Test
    void aCustomerComesBackWithContactDetailsAndBookingCount() {
        Instant joined = Instant.parse("2026-10-01T00:00:00Z");
        when(userRepository.findById(8L)).thenReturn(Optional.of(User.builder().id(8L).fullName("Palak Goyal")
                .email("palak@example.com").phone("+911234567890").emailVerified(true).role(Role.CUSTOMER)
                .createdAt(joined).build()));
        when(bookingRepository.countByCustomerId(8L)).thenReturn(4L);

        AdminCustomerResponse response = service.getCustomerForAdmin(8L);

        assertThat(response).isEqualTo(new AdminCustomerResponse(
                8L, "Palak Goyal", "palak@example.com", "+911234567890", true, joined, 4));
    }

    @Test
    void severalCustomersComeBackInRequestOrderWithUnknownAndNonCustomerIdsDropped() {
        User first = User.builder().id(8L).fullName("Palak").email("p@example.com").role(Role.CUSTOMER).build();
        User second = User.builder().id(9L).fullName("Rohan").email("r@example.com").role(Role.CUSTOMER).build();
        User professional = User.builder().id(3L).fullName("Pro").email("pro@example.com").role(Role.PROFESSIONAL).build();
        when(userRepository.findAllById(any())).thenReturn(List.of(first, professional, second));
        when(bookingRepository.countByCustomerId(8L)).thenReturn(1L);
        when(bookingRepository.countByCustomerId(9L)).thenReturn(0L);

        // 9 is requested before 8, 3 is a professional, 99 does not exist, and 8 is repeated.
        List<AdminCustomerResponse> result = service.getCustomersForAdmin(List.of(9L, 3L, 8L, 99L, 8L));

        assertThat(result).extracting(AdminCustomerResponse::id).containsExactly(9L, 8L);
        assertThat(result.get(1).bookingCount()).isEqualTo(1L);
    }

    @Test
    void aProfessionalOrAdminIdIsReportedAsNotFoundLikeAMissingOne() {
        when(userRepository.findById(3L)).thenReturn(Optional.of(
                User.builder().id(3L).fullName("Pro").role(Role.PROFESSIONAL).build()));
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getCustomerForAdmin(3L))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Customer not found: 3");
        assertThatThrownBy(() -> service.getCustomerForAdmin(99L))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Customer not found: 99");
    }
}
