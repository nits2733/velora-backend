package com.velora.backend.controller.commercial;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.commercial.CommercialSettingsResponse;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.commercial.CommercialQuotationService;
import com.velora.backend.service.commercial.CommercialSettingsService;
import com.velora.backend.service.estimate.EstimateInputService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static com.velora.backend.controller.common.WebLayerSupport.asStaff;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({CommercialQuotationController.class, EstimateInputController.class})
@WebLayerTest
class CommercialControllersWebTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private CommercialQuotationService quotations;
    @MockBean private CommercialSettingsService settings;
    @MockBean private EstimateInputService estimates;

    @Test
    void customersProfessionalsAndAnonymousCallersNeverReachTheCommercialEndpoints() throws Exception {
        for (String path : List.of("/api/commercial/settings", "/api/commercial/quotations/pending-approval",
                "/api/commercial/bookings/1/workspace", "/api/commercial/quotations/1", "/api/commercial/quotations/1/pdf",
                "/api/commercial/quotations/1/history", "/api/bookings/1/estimate-inputs")) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(as(3L, Role.PROFESSIONAL))).andExpect(status().isForbidden());
        }
        for (String path : List.of("/api/commercial/quotations/1/submit", "/api/commercial/quotations/1/send")) {
            mockMvc.perform(post(path).with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
        }
        mockMvc.perform(put("/api/commercial/bookings/1/quotation").with(as(2L, Role.CUSTOMER))
                .contentType(MediaType.APPLICATION_JSON).content("{\"costLines\":[],\"lineItems\":[]}")).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/commercial/settings/limits").with(as(3L, Role.PROFESSIONAL))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        verifyNoInteractions(quotations, settings, estimates);
    }

    @Test
    void aStaffMemberReachesTheServiceWhichThenDecidesByPermission() throws Exception {
        when(settings.get(any())).thenReturn(new CommercialSettingsResponse(null, null, null, null, null, null, null, null,
                null, null, null, List.of("Maximum discount"), null));
        mockMvc.perform(get("/api/commercial/settings").with(asStaff(4L, Permission.PREPARE_QUOTATIONS)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxDiscountPercent").doesNotExist())
                .andExpect(jsonPath("$.unconfigured[0]").value("Maximum discount"));
    }

    @Test
    void invalidMarginAndDiscountAreRefusedAtTheBoundary() throws Exception {
        String body = "{\"marginPercent\":100,\"discountPercent\":0,\"costLines\":[],\"lineItems\":[]}";
        mockMvc.perform(put("/api/commercial/bookings/1/quotation").with(asStaff(4L, Permission.PREPARE_QUOTATIONS))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        body = "{\"marginPercent\":10,\"discountPercent\":101,\"costLines\":[],\"lineItems\":[]}";
        mockMvc.perform(put("/api/commercial/bookings/1/quotation").with(asStaff(4L, Permission.PREPARE_QUOTATIONS))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        verifyNoInteractions(quotations);
    }
}
