package com.velora.backend.controller.project;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.project.CustomerProjectResponse;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.service.project.ProjectService;
import com.velora.backend.service.project.ProjectSupervisorService;
import com.velora.backend.service.project.ProjectTaskService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static com.velora.backend.controller.common.WebLayerSupport.asStaff;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({ProjectController.class, CustomerProjectController.class})
@WebLayerTest
class ProjectControllersWebTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private ProjectService projects;
    @MockBean private ProjectSupervisorService supervisors;
    @MockBean private ProjectTaskService tasks;

    @Test
    void customersProfessionalsAndAnonymousNeverReachTheInternalProjectApi() throws Exception {
        for (String path : List.of("/api/projects", "/api/projects/1", "/api/projects/1/history", "/api/projects/supervisors", "/api/projects/awaiting-creation")) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(as(3L, Role.PROFESSIONAL))).andExpect(status().isForbidden());
        }
        mockMvc.perform(post("/api/projects").with(as(2L, Role.CUSTOMER)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"quotationId\":1}")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/projects/1/start").with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/projects/1/primary-supervisor").with(as(2L, Role.CUSTOMER)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":1}")).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/projects/1/supervisors/2").with(as(3L, Role.PROFESSIONAL))).andExpect(status().isForbidden());
        verifyNoInteractions(projects, supervisors, tasks);
    }

    @Test
    void aMalformedCreateRequestIsRefusedAtTheBoundary() throws Exception {
        mockMvc.perform(post("/api/projects").with(asStaff(4L, Permission.CREATE_PROJECTS)).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/projects/1/cancel").with(asStaff(4L, Permission.CREATE_PROJECTS)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\" \"}")).andExpect(status().isBadRequest());
        verifyNoInteractions(projects);
    }

    @Test
    void aCustomerSeesOnlyTheirOwnProjectsReferenceDatesAndSupervisor() throws Exception {
        when(projects.customerView(2L, 10L)).thenReturn(new CustomerProjectResponse("GV-2026-001", LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), "Asha"));
        mockMvc.perform(get("/api/bookings/10/project").with(as(2L, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectCode").value("GV-2026-001"))
                .andExpect(jsonPath("$.supervisorName").value("Asha"))
                .andExpect(jsonPath("$.quotation").doesNotExist())
                .andExpect(jsonPath("$.tasks").doesNotExist());
        when(projects.customerView(3L, 10L)).thenThrow(new ResourceNotFoundException("No project found for request: 10"));
        mockMvc.perform(get("/api/bookings/10/project").with(as(3L, Role.CUSTOMER))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/bookings/10/project").with(asStaff(5L, Permission.CREATE_PROJECTS))).andExpect(status().isForbidden());
    }
}
