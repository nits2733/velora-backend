package com.velora.backend.controller.portfolio;

import com.velora.backend.controller.common.WebLayerTest;

import com.velora.backend.dto.portfolio.PortfolioItemResponse;
import com.velora.backend.dto.portfolio.SavePortfolioItemRequest;
import com.velora.backend.entity.user.Role;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.service.portfolio.PortfolioItemService;
import com.velora.backend.util.PageResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import com.velora.backend.dto.portfolio.PortfolioSearchFilter;
import com.velora.backend.dto.portfolio.PortfolioStatsResponse;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Portfolio browsing is admin-only under the admin-controlled assignment model (a
 * customer never picks a professional/portfolio item directly); upload/edit/delete
 * stays professional self-service on their own items. This is where that read/write
 * access split gets pinned - plus the query-parameter clamping that only exists in the
 * controller.
 */
@WebMvcTest(PortfolioItemController.class)
@WebLayerTest
class PortfolioItemControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PortfolioItemService portfolioItemService;

    @Test
    void browsingTheCatalogIsClosedToAnonymousCallers() throws Exception {
        mockMvc.perform(get("/api/portfolio"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(portfolioItemService);
    }

    @Test
    void browsingTheCatalogIsClosedToCustomersAndProfessionals() throws Exception {
        mockMvc.perform(get("/api/portfolio").with(as(1L, Role.CUSTOMER)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/portfolio").with(as(9L, Role.PROFESSIONAL)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(portfolioItemService);
    }

    @Test
    void browsingTheCatalogWithAnAdminTokenWorks() throws Exception {
        when(portfolioItemService.search(any(), any(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/portfolio").with(as(3L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void anAbsurdPageSizeIsClampedBeforeItReachesTheDatabase() throws Exception {
        when(portfolioItemService.search(any(), any(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 50, 0, 0, true));

        mockMvc.perform(get("/api/portfolio").with(as(3L, Role.ADMIN)).param("size", "5000").param("page", "-3"))
                .andExpect(status().isOk());

        verify(portfolioItemService).search(any(), eq("createdAt"), eq(false), eq(0), eq(50));
    }

    @Test
    void everyFilterAndTheSortReachTheService() throws Exception {
        when(portfolioItemService.search(any(), any(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/portfolio").with(as(3L, Role.ADMIN))
                        .param("category", "4").param("search", "PRT-108")
                        .param("style", "Japandi", "Warm Minimal").param("professionalId", "9")
                        .param("status", "DRAFT").param("sortBy", "mostReferenced").param("direction", "asc"))
                .andExpect(status().isOk());

        ArgumentCaptor<PortfolioSearchFilter> filter = ArgumentCaptor.forClass(PortfolioSearchFilter.class);
        verify(portfolioItemService).search(filter.capture(), eq("mostReferenced"), eq(true), eq(0), eq(20));
        assertThat(filter.getValue().categoryId()).isEqualTo(4L);
        assertThat(filter.getValue().search()).isEqualTo("PRT-108");
        assertThat(filter.getValue().styles()).containsExactly("Japandi", "Warm Minimal");
        assertThat(filter.getValue().professionalId()).isEqualTo(9L);
        assertThat(filter.getValue().status()).isEqualTo(PortfolioStatus.DRAFT);
    }

    @Test
    void anUnknownStatusIsABadRequest() throws Exception {
        mockMvc.perform(get("/api/portfolio").with(as(3L, Role.ADMIN)).param("status", "ARCHIVED"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(portfolioItemService);
    }

    @Test
    void statsAndStylesAreServedAndAreNotMistakenForAnId() throws Exception {
        when(portfolioItemService.stats()).thenReturn(new PortfolioStatsResponse(
                4, 4, 1, 2, new BigDecimal("432500"), new PortfolioStatsResponse.StyleCount("Warm Minimal", 2),
                List.of(new PortfolioStatsResponse.CategoryCount(1L, "Kitchen", 1)),
                new java.util.EnumMap<>(java.util.Map.of(PortfolioStatus.ACTIVE, 3L, PortfolioStatus.DRAFT, 1L))));
        when(portfolioItemService.styles()).thenReturn(List.of(new PortfolioStatsResponse.StyleCount("Japandi", 3)));

        mockMvc.perform(get("/api/portfolio/stats").with(as(3L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(4))
                .andExpect(jsonPath("$.topStyle.name").value("Warm Minimal"))
                .andExpect(jsonPath("$.byStatus.DRAFT").value(1));
        mockMvc.perform(get("/api/portfolio/styles").with(as(3L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Japandi"));
        mockMvc.perform(get("/api/portfolio/stats").with(as(9L, Role.PROFESSIONAL)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/portfolio/styles")).andExpect(status().isUnauthorized());
    }

    @Test
    void uploadingAnonymouslyIsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/portfolio")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"A Repaint","categoryId":8}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        verifyNoInteractions(portfolioItemService);
    }

    @Test
    void aCustomerCannotUploadAPortfolioItem() throws Exception {
        mockMvc.perform(post("/api/portfolio")
                        .with(as(1L, Role.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"A Repaint","categoryId":8}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verifyNoInteractions(portfolioItemService);
    }

    @Test
    void aProfessionalUploadsUnderTheirOwnIdTakenFromTheToken() throws Exception {
        when(portfolioItemService.create(eq(9L), any(SavePortfolioItemRequest.class)))
                .thenReturn(new PortfolioItemResponse(70L, "A Repaint", null, null, 9L, "Pro",
                        null, null, null, Instant.now(), PortfolioStatus.ACTIVE, List.of(), List.of(),
                        null, null, null, null, null, null, null, 0, 0));

        mockMvc.perform(post("/api/portfolio")
                        .with(as(9L, Role.PROFESSIONAL))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"A Repaint","categoryId":8}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(70));

        verify(portfolioItemService).create(eq(9L), any(SavePortfolioItemRequest.class));
    }

    @Test
    void deletingSomeoneElsesItemIsForbidden() throws Exception {
        org.mockito.Mockito.doThrow(new UnauthorizedActionException("You can only modify your own portfolio items"))
                .when(portfolioItemService).delete(9L, 70L);

        mockMvc.perform(delete("/api/portfolio/70").with(as(9L, Role.PROFESSIONAL)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You can only modify your own portfolio items"));
    }

    @Test
    void deletingAReferencedItemIsAConflict() throws Exception {
        org.mockito.Mockito.doThrow(new InvalidStateTransitionException(
                        "This portfolio item is referenced by an existing booking and cannot be deleted"))
                .when(portfolioItemService).delete(9L, 71L);

        mockMvc.perform(delete("/api/portfolio/71").with(as(9L, Role.PROFESSIONAL)))
                .andExpect(status().isConflict());
    }

    @Test
    void aSuccessfulDeleteReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/api/portfolio/72").with(as(9L, Role.PROFESSIONAL)))
                .andExpect(status().isNoContent());

        verify(portfolioItemService).delete(9L, 72L);
    }
}
