package com.velora.backend.controller.sitevisit;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.sitevisit.CustomerSiteVisitResponse;
import com.velora.backend.dto.sitevisit.SiteVisitListItemResponse;
import com.velora.backend.entity.sitevisit.SiteVisitStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.sitevisit.SiteVisitService;
import com.velora.backend.util.PageResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static com.velora.backend.controller.common.WebLayerSupport.asStaff;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({SiteVisitController.class, CustomerSiteVisitController.class})
@WebLayerTest
class SiteVisitControllerWebTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private SiteVisitService siteVisitService;

    private static final String SCHEDULE_BODY = "{\"bookingId\":1,\"visitorId\":2,\"scheduledAt\":\"2030-01-01T10:00:00Z\"}";

    @Test
    void aCustomerCannotReachTheInternalEndpoints() throws Exception {
        mockMvc.perform(get("/api/site-visits").with(as(5L, Role.CUSTOMER))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/site-visits").with(as(5L, Role.CUSTOMER)).contentType(MediaType.APPLICATION_JSON)
                .content(SCHEDULE_BODY)).andExpect(status().isForbidden());
        verifyNoInteractions(siteVisitService);
    }

    @Test
    void anonymousIsRejected() throws Exception {
        mockMvc.perform(get("/api/site-visits")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/bookings/1/site-visits")).andExpect(status().isUnauthorized());
    }

    @Test
    void staffWithoutTheSchedulingPermissionCannotSchedule() throws Exception {
        mockMvc.perform(post("/api/site-visits").with(asStaff(7L, Permission.SUPERVISE_PROJECTS))
                .contentType(MediaType.APPLICATION_JSON).content(SCHEDULE_BODY)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/site-visits/visitors").with(asStaff(7L, Permission.SUPERVISE_PROJECTS)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(siteVisitService);
    }

    @Test
    void anyInternalAccountMayListWhichTheServiceScopesToTheirOwnVisits() throws Exception {
        when(siteVisitService.list(any(), any(), any(), any())).thenReturn(new PageResponse<>(
                List.of(new SiteVisitListItemResponse(1L, 2L, "C", "Painting", "Pune", 7L, "V", Instant.parse("2030-01-01T10:00:00Z"),
                        SiteVisitStatus.SCHEDULED)), 0, 20, 1, 1, true));
        mockMvc.perform(get("/api/site-visits").with(asStaff(7L, Permission.SUPERVISE_PROJECTS)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].visitorName").value("V"));
    }

    @Test
    void aSchedulerGetsA201() throws Exception {
        mockMvc.perform(post("/api/site-visits").with(asStaff(8L, Permission.SCHEDULE_SITE_VISITS))
                .contentType(MediaType.APPLICATION_JSON).content(SCHEDULE_BODY)).andExpect(status().isCreated());
    }

    @Test
    void aMissingTimeIsABadRequest() throws Exception {
        mockMvc.perform(post("/api/site-visits").with(as(1L, Role.ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content("{\"bookingId\":1,\"visitorId\":2}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void theCustomerViewIsForCustomersOnlyAndExposesNothingInternal() throws Exception {
        when(siteVisitService.forCustomer(5L, 1L)).thenReturn(List.of(
                new CustomerSiteVisitResponse(9L, Instant.parse("2030-01-01T10:00:00Z"), "Sam", SiteVisitStatus.SCHEDULED)));
        mockMvc.perform(get("/api/bookings/1/site-visits").with(as(5L, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].visitorName").value("Sam"))
                .andExpect(jsonPath("$[0].inspectionReport").doesNotExist())
                .andExpect(jsonPath("$[0].measurements").doesNotExist())
                .andExpect(jsonPath("$[0].media").doesNotExist());
        mockMvc.perform(get("/api/bookings/1/site-visits").with(asStaff(7L, Permission.SCHEDULE_SITE_VISITS)))
                .andExpect(status().isForbidden());
    }
}
