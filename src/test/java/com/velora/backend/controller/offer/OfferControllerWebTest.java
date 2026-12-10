package com.velora.backend.controller.offer;

import com.velora.backend.controller.admin.AdminOfferController;
import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.offer.OfferPatch;
import com.velora.backend.dto.offer.OfferRequest;
import com.velora.backend.dto.offer.OfferResponse;
import com.velora.backend.entity.offer.OfferTargetType;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.offer.OfferService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({OfferController.class, AdminOfferController.class})
@WebLayerTest
class OfferControllerWebTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private OfferService offerService;

    @Test
    void theActiveListIsPublicCachedForAMinuteAndEmptyIsAnArray() throws Exception {
        when(offerService.listActive()).thenReturn(List.of());

        mockMvc.perform(get("/api/offers/active"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=60")))
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void nullFieldsAreSentAsNullNotOmitted() throws Exception {
        when(offerService.listActive()).thenReturn(List.of(new OfferResponse(1L, null, "Title", null, null, null, "NONE",
                null, null, new java.math.BigDecimal("1499.00"), new java.math.BigDecimal("499.00"), null, null)));

        mockMvc.perform(get("/api/offers/active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Title"))
                .andExpect(jsonPath("$[0].eyebrow").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$[0].endsAt").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$[0]").value(org.hamcrest.Matchers.hasKey("imageUrl")))
                .andExpect(jsonPath("$[0].originalPrice").value(1499.0))
                .andExpect(jsonPath("$[0].price").value(499.0))
                .andExpect(jsonPath("$[0].priceLabel").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$[0]").value(org.hamcrest.Matchers.hasKey("footnote")));

    }

    @Test
    void adminEndpointsAreAdminOnly() throws Exception {
        mockMvc.perform(get("/api/admin/offers")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/offers").with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/offers").with(as(3L, Role.PROFESSIONAL)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"x\",\"targetType\":\"NONE\"}")).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/admin/offers/1").with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
        verifyNoInteractions(offerService);
    }

    @Test
    void createReturns201AndPassesTheBodyThrough() throws Exception {
        mockMvc.perform(post("/api/admin/offers").with(as(1L, Role.ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Hi\",\"targetType\":\"EXPLORE\",\"endsAt\":\"2026-12-31T18:29:59Z\"}"))
                .andExpect(status().isCreated());

        ArgumentCaptor<OfferRequest> body = ArgumentCaptor.forClass(OfferRequest.class);
        verify(offerService).create(body.capture());
        assertThat(body.getValue().targetType()).isEqualTo(OfferTargetType.EXPLORE);
        assertThat(body.getValue().endsAt()).isEqualTo(Instant.parse("2026-12-31T18:29:59Z"));
    }

    @Test
    void updateTellsAnOmittedFieldFromAnExplicitNull() throws Exception {
        mockMvc.perform(put("/api/admin/offers/7").with(as(1L, Role.ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"New\",\"subtitle\":null}"))
                .andExpect(status().isOk());

        ArgumentCaptor<OfferPatch> patch = ArgumentCaptor.forClass(OfferPatch.class);
        verify(offerService).update(org.mockito.ArgumentMatchers.eq(7L), patch.capture());
        assertThat(patch.getValue().has("subtitle")).isTrue();
        assertThat(patch.getValue().values().subtitle()).isNull();
        assertThat(patch.getValue().has("eyebrow")).isFalse();
    }

    @Test
    void anUnknownTargetTypeOrABadDateIsA400() throws Exception {
        mockMvc.perform(put("/api/admin/offers/7").with(as(1L, Role.ADMIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"NOPE\"}")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/offers").with(as(1L, Role.ADMIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"x\",\"targetType\":\"NONE\",\"endsAt\":\"yesterday\"}")).andExpect(status().isBadRequest());
        verifyNoInteractions(offerService);
    }

    @Test
    void toggleAndDelete() throws Exception {
        mockMvc.perform(patch("/api/admin/offers/7/active").with(as(1L, Role.ADMIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}")).andExpect(status().isOk());
        verify(offerService).setActive(7L, false);

        mockMvc.perform(patch("/api/admin/offers/7/active").with(as(1L, Role.ADMIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/admin/offers/7").with(as(1L, Role.ADMIN))).andExpect(status().isNoContent());
        verify(offerService).delete(7L);
    }
}
