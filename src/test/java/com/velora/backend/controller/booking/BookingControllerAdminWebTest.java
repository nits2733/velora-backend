package com.velora.backend.controller.booking;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.booking.AdminBookingFilter;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.booking.RequestType;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.booking.BookingService;
import com.velora.backend.service.professional.ProfessionalMatchingService;
import com.velora.backend.util.PageResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The admin-only additions to the booking API: the all-bookings list, cancel-on-behalf and reassign. */
@WebMvcTest(BookingController.class)
@WebLayerTest
class BookingControllerAdminWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BookingService bookingService;

    @MockBean
    private ProfessionalMatchingService professionalMatchingService;

    @Test
    void anAdminListsEveryBookingWithFiltersAndUrgentFirstOrdering() throws Exception {
        when(bookingService.getBookingsForAdmin(any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/bookings")
                        .param("status", "PENDING", "CONFIRMED")
                        .param("requestType", "INDIVIDUAL_SERVICE")
                        .param("categoryId", "4")
                        .param("city", "Pune")
                        .param("urgent", "true")
                        .param("assigned", "false")
                        .param("professionalId", "9")
                        .param("customerId", "8")
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-31")
                        .param("q", "rahul")
                        .with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk());

        ArgumentCaptor<AdminBookingFilter> filter = ArgumentCaptor.forClass(AdminBookingFilter.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(bookingService).getBookingsForAdmin(filter.capture(), pageable.capture());

        AdminBookingFilter f = filter.getValue();
        assertThat(f.statuses()).containsExactly(BookingStatus.PENDING, BookingStatus.CONFIRMED);
        assertThat(f.requestType()).isEqualTo(RequestType.INDIVIDUAL_SERVICE);
        assertThat(f.categoryId()).isEqualTo(4L);
        assertThat(f.city()).isEqualTo("Pune");
        assertThat(f.urgent()).isTrue();
        assertThat(f.assigned()).isFalse();
        assertThat(f.professionalId()).isEqualTo(9L);
        assertThat(f.customerId()).isEqualTo(8L);
        assertThat(f.search()).isEqualTo("rahul");
        // The "to" day is inclusive, so the bound sent to the query is the start of the next day.
        assertThat(f.createdFrom()).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"));
        assertThat(f.createdBefore()).isEqualTo(Instant.parse("2027-01-01T00:00:00Z"));
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "urgent")
                .and(Sort.by(Sort.Direction.DESC, "createdAt")).and(Sort.by(Sort.Direction.DESC, "id")));
        verify(bookingService, never()).getBookingsForUser(any(), any(), any(), anyBoolean(), any());
    }

    @Test
    void anAdminListCapsThePageSize() throws Exception {
        when(bookingService.getBookingsForAdmin(any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 50, 0, 0, true));

        mockMvc.perform(get("/api/bookings").param("size", "500").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(bookingService).getBookingsForAdmin(any(), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(50);
    }

    @Test
    void anAdminCancelsOnTheCustomersBehalfThroughTheAdminPath() throws Exception {
        mockMvc.perform(patch("/api/bookings/5/cancel")
                        .with(as(1L, Role.ADMIN))
                        .contentType("application/json")
                        .content("{\"reason\":\"Customer called\"}"))
                .andExpect(status().isOk());

        verify(bookingService).cancelAsAdmin(5L, "Customer called", null);
        verify(bookingService, never()).cancel(any(), any(), any());
    }

    @Test
    void aProfessionalCannotCancelABooking() throws Exception {
        mockMvc.perform(patch("/api/bookings/5/cancel").with(as(2L, Role.PROFESSIONAL)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(bookingService);
    }

    @Test
    void anAdminReassignsAPendingBooking() throws Exception {
        mockMvc.perform(patch("/api/bookings/5/reassign")
                        .with(as(1L, Role.ADMIN))
                        .contentType("application/json")
                        .content("{\"professionalId\":7,\"reason\":\"No answer\"}"))
                .andExpect(status().isOk());

        verify(bookingService).reassignProfessional(5L, 7L, "No answer");
    }

    @Test
    void anAdminRecordsADeclineWithTheirOwnIdAndTheReason() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/bookings/5/assignment-declines")
                        .with(as(1L, Role.ADMIN)).contentType("application/json")
                        .content("{\"reason\":\"Unable to reach the site\"}"))
                .andExpect(status().isOk());

        verify(bookingService).recordAssignmentDecline(5L, 1L, "Unable to reach the site");
    }

    @Test
    void aDeclineNeedsAReasonAndIsAdminOnly() throws Exception {
        var post = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/bookings/5/assignment-declines");
        mockMvc.perform(post.with(as(1L, Role.ADMIN)).contentType("application/json").content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest());
        for (Role role : new Role[] {Role.CUSTOMER, Role.PROFESSIONAL}) {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/bookings/5/assignment-declines")
                            .with(as(2L, role)).contentType("application/json").content("{\"reason\":\"x\"}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/bookings/5/assignment-declines")
                            .with(as(2L, role)))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(bookingService);
    }

    @Test
    void reassignNeedsAProfessionalId() throws Exception {

        mockMvc.perform(patch("/api/bookings/5/reassign")
                        .with(as(1L, Role.ADMIN))
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(bookingService);
    }

    @Test
    void reassignIsClosedToEveryoneButAdmins() throws Exception {
        for (Role role : new Role[] {Role.CUSTOMER, Role.PROFESSIONAL}) {
            mockMvc.perform(patch("/api/bookings/5/reassign")
                            .with(as(2L, role))
                            .contentType("application/json")
                            .content("{\"professionalId\":7}"))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(patch("/api/bookings/5/reassign")
                        .contentType("application/json")
                        .content("{\"professionalId\":7}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(bookingService);
    }
}
