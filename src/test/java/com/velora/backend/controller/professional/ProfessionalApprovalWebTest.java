package com.velora.backend.controller.professional;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.professional.ProfessionalPublicProfileResponse;
import com.velora.backend.entity.professional.AvailabilityStatus;
import com.velora.backend.entity.professional.ProfessionalApprovalStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.service.professional.ProfessionalApprovalService;
import com.velora.backend.service.professional.ProfessionalService;
import com.velora.backend.service.review.ReviewService;
import com.velora.backend.util.PageResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProfessionalController.class)
@WebLayerTest
class ProfessionalApprovalWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ProfessionalService professionalService;

    @MockBean
    private ReviewService reviewService;

    @MockBean
    private ProfessionalApprovalService professionalApprovalService;

    private static ProfessionalPublicProfileResponse profile(ProfessionalApprovalStatus status, String note) {
        return new ProfessionalPublicProfileResponse(7L, "Asha Rao", null, 5, "Painting", "Pune",
                AvailabilityStatus.AVAILABLE, new BigDecimal("4.5"), 2, status, note);
    }

    @Test
    void anAdminApprovesAProfessional() throws Exception {
        when(professionalApprovalService.decide(7L, ProfessionalApprovalStatus.APPROVED, null))
                .thenReturn(profile(ProfessionalApprovalStatus.APPROVED, null));

        mockMvc.perform(patch("/api/professionals/7/approval").with(as(1L, Role.ADMIN))
                        .contentType("application/json").content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("APPROVED"))
                .andExpect(jsonPath("$.approvalNote").doesNotExist());
    }

    @Test
    void anAdminRejectsWithAReasonThatIsPassedThrough() throws Exception {
        when(professionalApprovalService.decide(7L, ProfessionalApprovalStatus.REJECTED, "Documents unclear"))
                .thenReturn(profile(ProfessionalApprovalStatus.REJECTED, "Documents unclear"));

        mockMvc.perform(patch("/api/professionals/7/approval").with(as(1L, Role.ADMIN))
                        .contentType("application/json")
                        .content("{\"status\":\"REJECTED\",\"reason\":\"Documents unclear\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalNote").value("Documents unclear"));
        verify(professionalApprovalService).decide(7L, ProfessionalApprovalStatus.REJECTED, "Documents unclear");
    }

    @Test
    void aStatusIsRequiredAndUnknownOnesAreRejected() throws Exception {
        mockMvc.perform(patch("/api/professionals/7/approval").with(as(1L, Role.ADMIN))
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/professionals/7/approval").with(as(1L, Role.ADMIN))
                        .contentType("application/json").content("{\"status\":\"MAYBE\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(professionalApprovalService);
    }

    @Test
    void anIllegalMoveSurfacesAsAConflict() throws Exception {
        when(professionalApprovalService.decide(7L, ProfessionalApprovalStatus.SUSPENDED, "x"))
                .thenThrow(new InvalidStateTransitionException("Cannot move a professional from PENDING to SUSPENDED"));

        mockMvc.perform(patch("/api/professionals/7/approval").with(as(1L, Role.ADMIN))
                        .contentType("application/json").content("{\"status\":\"SUSPENDED\",\"reason\":\"x\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void onlyAdminsCanDecide() throws Exception {
        for (Role role : new Role[] {Role.CUSTOMER, Role.PROFESSIONAL}) {
            mockMvc.perform(patch("/api/professionals/7/approval").with(as(2L, role))
                            .contentType("application/json").content("{\"status\":\"APPROVED\"}"))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(patch("/api/professionals/7/approval")
                        .contentType("application/json").content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(professionalApprovalService);
    }

    @Test
    void theDirectoryCanBeFilteredByApprovalStatus() throws Exception {
        when(professionalService.search(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/professionals").param("approvalStatus", "PENDING").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk());

        verify(professionalService).search(any(), any(), any(), any(), any(), any(),
                eq(ProfessionalApprovalStatus.PENDING), any());
    }
}
