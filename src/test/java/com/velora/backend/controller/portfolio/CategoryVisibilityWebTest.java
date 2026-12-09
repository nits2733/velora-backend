package com.velora.backend.controller.portfolio;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.portfolio.CategoryResponse;
import com.velora.backend.entity.portfolio.ServiceGroup;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.portfolio.CategoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Hidden categories are for the admin's eyes only, whatever a caller puts in the query string. */
@WebMvcTest(CategoryController.class)
@WebLayerTest
class CategoryVisibilityWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CategoryService categoryService;

    private static CategoryResponse category(String name, boolean active) {
        return new CategoryResponse(1L, name, null, ServiceGroup.INDIVIDUAL_SERVICE, null, null, List.of(), active,
                2, "droplet", "Leak-free.", "Repairs.", "Essential Works", List.of("Taps"));
    }

    @Test
    void aGuestGetsTheCustomerListAndCannotAskForHiddenOnes() throws Exception {
        when(categoryService.getAllCategories(false)).thenReturn(List.of(category("Plumbing", true)));

        mockMvc.perform(get("/api/categories").param("includeInactive", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Plumbing"))
                .andExpect(jsonPath("$[0].icon").value("droplet"))
                .andExpect(jsonPath("$[0].blurb").value("Leak-free."))
                .andExpect(jsonPath("$[0].scope").value("Repairs."))
                .andExpect(jsonPath("$[0].browseGroup").value("Essential Works"))
                .andExpect(jsonPath("$[0].typicalJobs[0]").value("Taps"))
                .andExpect(jsonPath("$[0].displayOrder").value(2));

        verify(categoryService).getAllCategories(false);
        verifyNoMoreInteractions(categoryService);
    }

    @Test
    void aCustomerAskingForHiddenOnesStillGetsTheCustomerList() throws Exception {
        when(categoryService.getAllCategories(false)).thenReturn(List.of());

        mockMvc.perform(get("/api/categories").param("includeInactive", "true").with(as(7L, Role.CUSTOMER)))
                .andExpect(status().isOk());

        verify(categoryService).getAllCategories(false);
        verifyNoMoreInteractions(categoryService);
    }

    @Test
    void anAdminAsksForHiddenOnesAndGetsThem() throws Exception {
        when(categoryService.getAllCategories(true)).thenReturn(List.of(category("Hidden", false)));

        mockMvc.perform(get("/api/categories").param("includeInactive", "true").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].active").value(false));
        mockMvc.perform(get("/api/categories").with(as(1L, Role.ADMIN))).andExpect(status().isOk());

        verify(categoryService).getAllCategories(true);
        verify(categoryService).getAllCategories(false);
    }

    @Test
    void anIconMustBeALowerCaseName() throws Exception {
        for (String bad : new String[] {"Droplet", "has space", "x".repeat(41), "a_b"}) {
            mockMvc.perform(post("/api/categories").with(as(1L, Role.ADMIN)).contentType("application/json")
                            .content("{\"name\":\"X\",\"serviceGroup\":\"INDIVIDUAL_SERVICE\",\"icon\":\"" + bad + "\"}"))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/categories").with(as(1L, Role.ADMIN)).contentType("application/json")
                        .content("{\"name\":\"X\",\"serviceGroup\":\"INDIVIDUAL_SERVICE\",\"icon\":\"edit-3\",\"displayOrder\":10000}"))
                .andExpect(status().isBadRequest());
    }
}
