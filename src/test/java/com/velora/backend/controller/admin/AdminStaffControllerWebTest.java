package com.velora.backend.controller.admin;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.dto.staff.MyAccessResponse;
import com.velora.backend.dto.staff.StaffResponse;
import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.mapper.staff.StaffMapper;
import com.velora.backend.service.staff.StaffService;
import com.velora.backend.util.PageResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static com.velora.backend.controller.common.WebLayerSupport.asStaff;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminStaffController.class)
@WebLayerTest
@Import(StaffMapper.class)
class AdminStaffControllerWebTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private StaffService staffService;

    private static StaffResponse staff(long id) {
        return new StaffResponse(id, "s" + id + "@velora.test", "Staff " + id, null, Role.STAFF, false,
                AccountStatus.ACTIVE, List.of(Permission.MANAGE_CUSTOMERS), null, Instant.parse("2026-12-21T00:00:00Z"));
    }

    @Test
    void managementEndpointsNeedTheManageStaffPermission() throws Exception {
        for (String path : List.of("/api/admin/staff", "/api/admin/staff/permissions")) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(as(3L, Role.PROFESSIONAL))).andExpect(status().isForbidden());
            // A staff member with other duties but not this one is refused too: the check is the permission, not the role.
            mockMvc.perform(get(path).with(asStaff(4L, Permission.RECORD_PAYMENTS))).andExpect(status().isForbidden());
        }
        mockMvc.perform(post("/api/admin/staff").with(asStaff(4L, Permission.RECORD_PAYMENTS))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"a@b.test\",\"fullName\":\"A\"}")).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/staff/9/permissions").with(asStaff(4L, Permission.RECORD_PAYMENTS))
                .contentType(MediaType.APPLICATION_JSON).content("{\"permissions\":[]}")).andExpect(status().isForbidden());
        verifyNoInteractions(staffService);
    }

    @Test
    void theLegacyAdminAndAStaffManagerMayListStaff() throws Exception {
        when(staffService.list(any())).thenReturn(new PageResponse<>(List.of(staff(10L)), 0, 20, 1, 1, true));

        mockMvc.perform(get("/api/admin/staff").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].fullName").value("Staff 10"));
        mockMvc.perform(get("/api/admin/staff").with(asStaff(5L, Permission.MANAGE_STAFF)))
                .andExpect(status().isOk());
    }

    @Test
    void catalogueMarksDirectorLevelPermissions() throws Exception {
        mockMvc.perform(get("/api/admin/staff/permissions").with(as(1L, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code=='VERIFY_PAYMENTS')].directorLevel").value(true))
                .andExpect(jsonPath("$[?(@.code=='RECORD_PAYMENTS')].directorLevel").value(false));
    }

    @Test
    void createReturns201AndValidatesTheBody() throws Exception {
        when(staffService.create(eq(1L), any())).thenReturn(staff(11L));

        mockMvc.perform(post("/api/admin/staff").with(as(1L, Role.ADMIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"new@velora.test\",\"fullName\":\"New Person\",\"permissions\":[\"MANAGE_CUSTOMERS\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(11));

        mockMvc.perform(post("/api/admin/staff").with(as(1L, Role.ADMIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"not-an-email\",\"fullName\":\"\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/staff").with(as(1L, Role.ADMIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"x@velora.test\",\"fullName\":\"X\",\"permissions\":[\"NOT_A_PERMISSION\"]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updatesGoThroughTheServiceWithTheCallersId() throws Exception {
        when(staffService.updatePermissions(eq(1L), eq(10L), any())).thenReturn(staff(10L));
        when(staffService.updateStatus(1L, 10L, AccountStatus.SUSPENDED)).thenReturn(staff(10L));

        mockMvc.perform(put("/api/admin/staff/10/permissions").with(as(1L, Role.ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content("{\"permissions\":[\"MANAGE_CUSTOMERS\"]}"))
                .andExpect(status().isOk());
        verify(staffService).updatePermissions(1L, 10L, EnumSet.of(Permission.MANAGE_CUSTOMERS));

        mockMvc.perform(put("/api/admin/staff/10/status").with(as(1L, Role.ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk());
        verify(staffService).updateStatus(1L, 10L, AccountStatus.SUSPENDED);

        mockMvc.perform(put("/api/admin/staff/10/permissions").with(as(1L, Role.ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
    }

    @Test
    void anyInternalAccountCanReadItsOwnAccessButCustomersCannot() throws Exception {
        when(staffService.myAccess(4L)).thenReturn(new MyAccessResponse(4L, Role.STAFF, List.of(Permission.RECORD_PAYMENTS)));

        mockMvc.perform(get("/api/admin/staff/me/access").with(asStaff(4L, Permission.RECORD_PAYMENTS)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions[0]").value("RECORD_PAYMENTS"));
        mockMvc.perform(get("/api/admin/staff/me/access").with(as(2L, Role.CUSTOMER))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/staff/me/access")).andExpect(status().isUnauthorized());
    }
}
