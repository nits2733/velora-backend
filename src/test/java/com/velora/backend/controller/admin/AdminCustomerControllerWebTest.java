package com.velora.backend.controller.admin;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.user.AdminCustomerFilter;
import com.velora.backend.dto.user.AdminCustomerResponse;
import com.velora.backend.dto.user.AdminCustomerStatsResponse;
import com.velora.backend.dto.user.CustomerSegment;
import com.velora.backend.dto.user.CustomerStatus;
import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.service.user.AdminCustomerService;
import com.velora.backend.util.PageResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminCustomerController.class)
@WebLayerTest
class AdminCustomerControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminCustomerService adminCustomerService;

    private static AdminCustomerResponse customer(long id, CustomerStatus status) {
        return new AdminCustomerResponse(id, "Palak Goyal", "palak@example.com", "+911234567890", true,
                Instant.parse("2026-10-01T00:00:00Z"), "Pune", 4, 1, 2, new BigDecimal("142500"),
                Instant.parse("2026-12-01T00:00:00Z"), status, status == CustomerStatus.FLAGGED, null, null, null, null);
    }

    private static PageResponse<AdminCustomerResponse> page(AdminCustomerResponse... rows) {
        return new PageResponse<>(List.of(rows), 0, 20, rows.length, 1, true);
    }

    @Test
    void theListPassesEveryFilterAndTheSortThrough() throws Exception {
        when(adminCustomerService.list(any(), anyInt(), anyInt())).thenReturn(page(customer(8, CustomerStatus.ACTIVE)));

        mockMvc.perform(get("/api/admin/customers")
                        .param("search", "palak").param("city", "Pune").param("status", "FLAGGED")
                        .param("segment", "HIGH_VALUE").param("minSpend", "50000").param("minBookings", "3")
                        .param("sortBy", "totalSpend").param("direction", "asc")
                        .param("page", "2").param("size", "10")
                        .with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].totalSpend").value(142500))
                .andExpect(jsonPath("$.content[0].city").value("Pune"));

        ArgumentCaptor<AdminCustomerFilter> filter = ArgumentCaptor.forClass(AdminCustomerFilter.class);
        verify(adminCustomerService).list(filter.capture(), eq(2), eq(10));
        AdminCustomerFilter f = filter.getValue();
        assertThat(f.search()).isEqualTo("palak");
        assertThat(f.city()).isEqualTo("Pune");
        assertThat(f.status()).isEqualTo(CustomerStatus.FLAGGED);
        assertThat(f.segment()).isEqualTo(CustomerSegment.HIGH_VALUE);
        assertThat(f.minSpend()).isEqualByComparingTo("50000");
        assertThat(f.minBookings()).isEqualTo(3);
        assertThat(f.sortBy()).isEqualTo("totalSpend");
        assertThat(f.ascending()).isTrue();
    }

    @Test
    void theListDefaultsToNewestFirstAndCapsThePageSize() throws Exception {
        when(adminCustomerService.list(any(), anyInt(), anyInt())).thenReturn(page());

        mockMvc.perform(get("/api/admin/customers").param("size", "500").param("page", "-3").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk());

        ArgumentCaptor<AdminCustomerFilter> filter = ArgumentCaptor.forClass(AdminCustomerFilter.class);
        verify(adminCustomerService).list(filter.capture(), eq(0), eq(50));
        assertThat(filter.getValue().sortBy()).isEqualTo("createdAt");
        assertThat(filter.getValue().ascending()).isFalse();
    }

    @Test
    void anUnknownStatusOrSegmentIsABadRequest() throws Exception {
        mockMvc.perform(get("/api/admin/customers").param("status", "NOPE").with(as(1L, Role.ADMIN)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/customers").param("segment", "NOPE").with(as(1L, Role.ADMIN)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(adminCustomerService);
    }

    @Test
    void theIdsBatchStillWorksOnTheSamePathAndIsCappedAtFifty() throws Exception {
        when(adminCustomerService.getMany(List.of(8L, 9L))).thenReturn(List.of(
                customer(8, CustomerStatus.ACTIVE), customer(9, CustomerStatus.SUSPENDED)));

        mockMvc.perform(get("/api/admin/customers").param("ids", "8,9").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(8))
                .andExpect(jsonPath("$[1].status").value("SUSPENDED"));
        verify(adminCustomerService, org.mockito.Mockito.never()).list(any(), anyInt(), anyInt());

        String tooMany = java.util.stream.IntStream.rangeClosed(1, 51)
                .mapToObj(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        mockMvc.perform(get("/api/admin/customers").param("ids", tooMany).with(as(1L, Role.ADMIN)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void statsPassTheTimeZoneThrough() throws Exception {
        when(adminCustomerService.stats("Asia/Kolkata")).thenReturn(new AdminCustomerStatsResponse(1284, 30, 24, 342, 545, 14, 2));

        mockMvc.perform(get("/api/admin/customers/stats").param("zone", "Asia/Kolkata").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCustomers").value(1284))
                .andExpect(jsonPath("$.newPrevMonth").value(24))
                .andExpect(jsonPath("$.suspendedCount").value(2));
    }

    @Test
    void theDetailIsRoutedByIdAndAnUnknownCustomerIsNotFound() throws Exception {
        when(adminCustomerService.get(8L)).thenReturn(customer(8, CustomerStatus.ACTIVE));
        when(adminCustomerService.get(99L)).thenThrow(new ResourceNotFoundException("Customer not found: 99"));

        mockMvc.perform(get("/api/admin/customers/8").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(true))
                .andExpect(jsonPath("$.bookingCount").value(4))
                .andExpect(jsonPath("$.cancellationCount").value(1))
                .andExpect(jsonPath("$.reviewCount").value(2));
        mockMvc.perform(get("/api/admin/customers/99").with(as(1L, Role.ADMIN)))
                .andExpect(status().isNotFound());
    }

    @Test
    void anAdminSavesANoteAndAnOversizedOneIsRejected() throws Exception {
        when(adminCustomerService.setNote(8L, "Prefers mornings")).thenReturn(customer(8, CustomerStatus.ACTIVE));

        mockMvc.perform(put("/api/admin/customers/8/note").with(as(1L, Role.ADMIN))
                        .contentType("application/json").content("{\"note\":\"Prefers mornings\"}"))
                .andExpect(status().isOk());
        verify(adminCustomerService).setNote(8L, "Prefers mornings");

        mockMvc.perform(put("/api/admin/customers/8/note").with(as(1L, Role.ADMIN))
                        .contentType("application/json").content("{\"note\":\"" + "x".repeat(2001) + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anAdminFlagsAndUnflags() throws Exception {
        when(adminCustomerService.setFlag(8L, true, "Repeated cancellations")).thenReturn(customer(8, CustomerStatus.FLAGGED));
        when(adminCustomerService.setFlag(8L, false, null)).thenReturn(customer(8, CustomerStatus.ACTIVE));

        mockMvc.perform(patch("/api/admin/customers/8/flag").with(as(1L, Role.ADMIN))
                        .contentType("application/json").content("{\"flagged\":true,\"reason\":\"Repeated cancellations\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FLAGGED"));
        mockMvc.perform(patch("/api/admin/customers/8/flag").with(as(1L, Role.ADMIN))
                        .contentType("application/json").content("{\"flagged\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mockMvc.perform(patch("/api/admin/customers/8/flag").with(as(1L, Role.ADMIN))
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anAdminSuspendsAndAConflictingMoveIsRejected() throws Exception {
        when(adminCustomerService.setStatus(8L, AccountStatus.SUSPENDED, "Abusive")).thenReturn(customer(8, CustomerStatus.SUSPENDED));
        when(adminCustomerService.setStatus(8L, AccountStatus.ACTIVE, null))
                .thenThrow(new InvalidStateTransitionException("This customer is already ACTIVE"));

        mockMvc.perform(patch("/api/admin/customers/8/status").with(as(1L, Role.ADMIN))
                        .contentType("application/json").content("{\"status\":\"SUSPENDED\",\"reason\":\"Abusive\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
        mockMvc.perform(patch("/api/admin/customers/8/status").with(as(1L, Role.ADMIN))
                        .contentType("application/json").content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(patch("/api/admin/customers/8/status").with(as(1L, Role.ADMIN))
                        .contentType("application/json").content("{\"status\":\"BANNED\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void everythingHereIsClosedToNonAdmins() throws Exception {
        String[] reads = {"/api/admin/customers", "/api/admin/customers/stats", "/api/admin/customers/8"};
        for (String path : reads) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(as(3L, Role.PROFESSIONAL))).andExpect(status().isForbidden());
        }
        mockMvc.perform(put("/api/admin/customers/8/note").with(as(2L, Role.CUSTOMER))
                        .contentType("application/json").content("{\"note\":\"x\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/customers/8/flag").with(as(3L, Role.PROFESSIONAL))
                        .contentType("application/json").content("{\"flagged\":true}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/customers/8/status")
                        .contentType("application/json").content("{\"status\":\"SUSPENDED\",\"reason\":\"x\"}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(adminCustomerService);
    }
}
