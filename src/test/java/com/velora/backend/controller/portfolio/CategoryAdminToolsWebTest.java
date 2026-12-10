package com.velora.backend.controller.portfolio;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.portfolio.CategoryReassignResponse;
import com.velora.backend.dto.portfolio.CategoryResponse;
import com.velora.backend.dto.portfolio.PortfolioItemResponse;
import com.velora.backend.entity.portfolio.PortfolioStatus;
import com.velora.backend.entity.portfolio.ServiceGroup;
import com.velora.backend.entity.user.Role;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.service.portfolio.CategoryService;
import com.velora.backend.service.portfolio.PortfolioItemService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({CategoryController.class, PortfolioItemController.class})
@WebLayerTest
class CategoryAdminToolsWebTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private CategoryService categoryService;
    @MockBean private PortfolioItemService portfolioItemService;

    private static final String REASSIGN = "{\"targetCategoryId\":2,\"deleteSource\":true}";

    @Test
    void reassignIsAdminOnly() throws Exception {
        mockMvc.perform(post("/api/categories/1/reassign").contentType(MediaType.APPLICATION_JSON).content(REASSIGN))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/categories/1/reassign").with(as(5L, Role.PROFESSIONAL))
                        .contentType(MediaType.APPLICATION_JSON).content(REASSIGN))
                .andExpect(status().isForbidden());
        verifyNoInteractions(categoryService);
    }

    @Test
    void reassignReturnsWhatHappened() throws Exception {
        when(categoryService.reassignPortfolio(eq(1L), any())).thenReturn(new CategoryReassignResponse(1L, 2L, 4, true));

        mockMvc.perform(post("/api/categories/1/reassign").with(as(1L, Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content(REASSIGN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceCategoryId").value(1))
                .andExpect(jsonPath("$.targetCategoryId").value(2))
                .andExpect(jsonPath("$.movedPortfolioItems").value(4))
                .andExpect(jsonPath("$.sourceDeleted").value(true));
    }

    @Test
    void reassignValidatesTheBodyAndSurfacesConflicts() throws Exception {
        mockMvc.perform(post("/api/categories/1/reassign").with(as(1L, Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());

        when(categoryService.reassignPortfolio(eq(1L), any()))
                .thenThrow(new InvalidStateTransitionException("Category is referenced by bookings and cannot be deleted"));
        mockMvc.perform(post("/api/categories/1/reassign").with(as(1L, Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content(REASSIGN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Category is referenced by bookings and cannot be deleted"));
    }

    @Test
    void patchIsAdminOnlyAndPartial() throws Exception {
        mockMvc.perform(patch("/api/categories/1").with(as(5L, Role.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isForbidden());

        when(categoryService.patchCategory(eq(1L), any())).thenReturn(new CategoryResponse(1L, "Kitchen", null,
                ServiceGroup.HOME_PROJECT, null, null, List.of(), false, null, null, null, null, null, List.of()));
        mockMvc.perform(patch("/api/categories/1").with(as(1L, Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void publishAndUnpublishAreAdminOnly() throws Exception {
        mockMvc.perform(patch("/api/portfolio/7/status").with(as(5L, Role.PROFESSIONAL))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DRAFT\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/portfolio/7/status").with(as(1L, Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());

        when(portfolioItemService.updateStatus(7L, PortfolioStatus.DRAFT)).thenReturn(
                new PortfolioItemResponse(7L, "T", null, null, null, null, null, null, null, null, PortfolioStatus.DRAFT,
                        List.of(), List.of(), null, null, null, null, null, null, null, 0, 0));
        mockMvc.perform(patch("/api/portfolio/7/status").with(as(1L, Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DRAFT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }
}
