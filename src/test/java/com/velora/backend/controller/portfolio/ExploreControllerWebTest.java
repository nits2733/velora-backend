package com.velora.backend.controller.portfolio;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.portfolio.ExploreDesignDetailResponse;
import com.velora.backend.dto.portfolio.ExploreDesignResponse;
import com.velora.backend.dto.portfolio.ExploreSearchFilter;
import com.velora.backend.dto.portfolio.PortfolioStatsResponse.StyleCount;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.service.portfolio.ExploreService;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The customer app's read-only design endpoints work for a guest: no token, and nothing internal in the answer. */
@WebMvcTest(ExploreController.class)
@WebLayerTest
class ExploreControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ExploreService exploreService;

    private static ExploreDesignResponse row() {
        return new ExploreDesignResponse(7L, "Warm Kitchen", "A calm kitchen.", 3L, "Kitchen", "https://img/7.jpg",
                new BigDecimal("1.333"), "Spa Ensuite", List.of("Japandi"), 2, new BigDecimal("640000"),
                Instant.parse("2026-12-01T00:00:00Z"));
    }

    @Test
    void aGuestBrowsesDesignsWithNoToken() throws Exception {
        when(exploreService.list(any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(row()), 0, 20, 1, 1, true));

        mockMvc.perform(get("/api/explore/designs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Warm Kitchen"))
                .andExpect(jsonPath("$.content[0].summary").value("A calm kitchen."))
                .andExpect(jsonPath("$.content[0].coverAspectRatio").value(1.333))
                .andExpect(jsonPath("$.content[0].badge").value("Spa Ensuite"))
                .andExpect(jsonPath("$.content[0].imageCount").value(2))
                .andExpect(jsonPath("$.content[0].professionalName").doesNotExist())
                .andExpect(jsonPath("$.content[0].status").doesNotExist())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=120")));
    }

    @Test
    void filtersSortAndPagingReachTheService() throws Exception {
        when(exploreService.list(any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/explore/designs").param("category", "3").param("style", "Japandi", "Warm Minimal")
                        .param("search", "oak").param("sortBy", "newest").param("page", "2").param("size", "10"))
                .andExpect(status().isOk());

        ArgumentCaptor<ExploreSearchFilter> filter = ArgumentCaptor.forClass(ExploreSearchFilter.class);
        verify(exploreService).list(filter.capture(), eq("newest"), eq(2), eq(10));
        assertThat(filter.getValue().categoryId()).isEqualTo(3L);
        assertThat(filter.getValue().styles()).containsExactly("Japandi", "Warm Minimal");
        assertThat(filter.getValue().search()).isEqualTo("oak");
    }

    @Test
    void theDefaultSortIsCuratedAndThePageSizeIsCapped() throws Exception {
        when(exploreService.list(any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 50, 0, 0, true));

        mockMvc.perform(get("/api/explore/designs").param("size", "9999").param("page", "-4"))
                .andExpect(status().isOk());

        verify(exploreService).list(any(), eq("curated"), eq(0), eq(50));
    }

    @Test
    void aGuestOpensOneDesignAndAMissingOneIsNotFound() throws Exception {
        when(exploreService.get(7L)).thenReturn(new ExploreDesignDetailResponse(7L, "Warm Kitchen", "Long text", 3L,
                "Kitchen", "https://img/7.jpg", null, null, List.of("Japandi"), List.of("https://img/7.jpg", "https://img/7b.jpg"),
                null, new BigDecimal("180"), "8-10 weeks", null, null, null, "Matte oak", Instant.parse("2026-12-01T00:00:00Z")));
        when(exploreService.get(99L)).thenThrow(new ResourceNotFoundException("Design not found: 99"));

        mockMvc.perform(get("/api/explore/designs/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.images.length()").value(2))
                .andExpect(jsonPath("$.areaSqft").value(180))
                .andExpect(jsonPath("$.materials").value("Matte oak"))
                .andExpect(jsonPath("$.priceEstimate").doesNotExist());
        mockMvc.perform(get("/api/explore/designs/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Design not found: 99"));
    }

    @Test
    void stylesAreAvailableToAGuestToo() throws Exception {
        when(exploreService.styles()).thenReturn(List.of(new StyleCount("Japandi", 3)));

        mockMvc.perform(get("/api/explore/styles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Japandi"))
                .andExpect(jsonPath("$[0].count").value(3));
    }

    @Test
    void theEndpointsAreReadOnly() throws Exception {
        mockMvc.perform(post("/api/explore/designs")).andExpect(status().isUnauthorized());
    }
}
