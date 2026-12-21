package com.velora.backend.controller.project;

import com.velora.backend.dto.project.AssignSupervisorRequest;
import com.velora.backend.dto.project.AwaitingQuotationResponse;
import com.velora.backend.dto.project.CreateProjectRequest;
import com.velora.backend.dto.project.ProjectHistoryResponse;
import com.velora.backend.dto.project.ProjectListItem;
import com.velora.backend.dto.project.ProjectReasonRequest;
import com.velora.backend.dto.project.ProjectResponse;
import com.velora.backend.dto.project.SaveTaskRequest;
import com.velora.backend.dto.project.SupervisorOptionResponse;
import com.velora.backend.dto.project.UpdateProjectRequest;
import com.velora.backend.entity.project.ProjectStatus;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.project.ProjectService;
import com.velora.backend.service.project.ProjectSupervisorService;
import com.velora.backend.service.project.ProjectTaskService;
import com.velora.backend.util.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Projects (internal). The gate here is coarse (ADMIN/STAFF); the exact permission, and for supervisors the
 * "assigned to this project" rule, are decided in the services so no caller can bypass them.
 */
@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
@Tag(name = "Projects", description = "Projects from accepted quotations, supervisors, dates and planning tasks (internal)")
public class ProjectController {

    private static final int MAX_PAGE_SIZE = 50;

    private final ProjectService projects;
    private final ProjectSupervisorService supervisors;
    private final ProjectTaskService tasks;

    @GetMapping("/awaiting-creation")
    @Operation(summary = "Accepted quotations that do not have a project yet")
    public ResponseEntity<PageResponse<AwaitingQuotationResponse>> awaiting(@AuthenticationPrincipal UserPrincipal p,
                                                                            @RequestParam(defaultValue = "0") int page,
                                                                            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(projects.awaitingCreation(p, pageable(page, size)));
    }

    @GetMapping
    @Operation(summary = "Projects. Supervisors only ever receive the projects they are assigned to")
    public ResponseEntity<PageResponse<ProjectListItem>> list(@AuthenticationPrincipal UserPrincipal p,
                                                              @RequestParam(required = false) ProjectStatus status,
                                                              @RequestParam(required = false) String search,
                                                              @RequestParam(required = false) Long supervisorId,
                                                              @RequestParam(required = false) Boolean delayed,
                                                              @RequestParam(defaultValue = "false") boolean mine,
                                                              @RequestParam(defaultValue = "0") int page,
                                                              @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(projects.list(p, new ProjectService.Filter(status, search, supervisorId, delayed, mine), pageable(page, size)));
    }

    @GetMapping("/supervisors")
    @Operation(summary = "People who can be assigned as supervisors, with their live workload")
    public ResponseEntity<List<SupervisorOptionResponse>> eligible(@AuthenticationPrincipal UserPrincipal p) {
        return ResponseEntity.ok(supervisors.eligible(p));
    }

    @PostMapping
    @Operation(summary = "Create the project for an accepted quotation. Repeating it returns the existing project (200)")
    public ResponseEntity<ProjectResponse> create(@AuthenticationPrincipal UserPrincipal p, @Valid @RequestBody CreateProjectRequest request) {
        ProjectService.Created result = projects.create(p, request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.project());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProjectResponse> get(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(projects.get(p, id));
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<ProjectHistoryResponse> history(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(projects.history(p, id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Change the description and planned dates")
    public ResponseEntity<ProjectResponse> update(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                  @Valid @RequestBody UpdateProjectRequest request) {
        return ResponseEntity.ok(projects.update(p, id, request));
    }

    @PutMapping("/{id}/primary-supervisor")
    @Operation(summary = "Assign or replace the primary supervisor (the old assignment stays in the history)")
    public ResponseEntity<ProjectResponse> primary(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                   @Valid @RequestBody AssignSupervisorRequest request) {
        return ResponseEntity.ok(supervisors.assignPrimary(p, id, request.userId(), request.reason()));
    }

    @PostMapping("/{id}/supervisors")
    @Operation(summary = "Add an additional supervisor")
    public ResponseEntity<ProjectResponse> addSupervisor(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                         @Valid @RequestBody AssignSupervisorRequest request) {
        return ResponseEntity.ok(supervisors.addAdditional(p, id, request.userId()));
    }

    @DeleteMapping("/{id}/supervisors/{userId}")
    @Operation(summary = "Remove an additional supervisor (the primary can only be replaced)")
    public ResponseEntity<ProjectResponse> removeSupervisor(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                            @PathVariable Long userId, @RequestParam(required = false) String reason) {
        return ResponseEntity.ok(supervisors.removeAdditional(p, id, userId, reason));
    }

    @PostMapping("/{id}/start")
    @Operation(summary = "Start execution: needs a primary supervisor and the initial-payment condition (verified payment or Director exception)")
    public ResponseEntity<ProjectResponse> start(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(projects.start(p, id));
    }

    @PostMapping("/{id}/hold")
    public ResponseEntity<ProjectResponse> hold(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                @Valid @RequestBody ProjectReasonRequest request) {
        return ResponseEntity.ok(projects.hold(p, id, request.reason()));
    }

    @PostMapping("/{id}/resume")
    public ResponseEntity<ProjectResponse> resume(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return ResponseEntity.ok(projects.resume(p, id));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<ProjectResponse> cancel(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                  @Valid @RequestBody ProjectReasonRequest request) {
        return ResponseEntity.ok(projects.cancel(p, id, request.reason()));
    }

    @PostMapping("/{id}/advance-exception")
    @Operation(summary = "Director only: authorise starting without the initial payment (recorded with reason)")
    public ResponseEntity<ProjectResponse> advanceException(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                            @Valid @RequestBody ProjectReasonRequest request) {
        return ResponseEntity.ok(projects.grantAdvanceException(p, id, request.reason()));
    }

    @PostMapping("/{id}/tasks")
    public ResponseEntity<ProjectResponse> addTask(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                   @Valid @RequestBody SaveTaskRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tasks.add(p, id, request));
    }

    @PutMapping("/{id}/tasks/{taskId}")
    public ResponseEntity<ProjectResponse> updateTask(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                                      @PathVariable Long taskId, @Valid @RequestBody SaveTaskRequest request) {
        return ResponseEntity.ok(tasks.update(p, id, taskId, request));
    }

    @PostMapping("/{id}/tasks/{taskId}/complete")
    public ResponseEntity<ProjectResponse> completeTask(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id, @PathVariable Long taskId) {
        return ResponseEntity.ok(tasks.complete(p, id, taskId));
    }

    @DeleteMapping("/{id}/tasks/{taskId}")
    public ResponseEntity<ProjectResponse> removeTask(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id, @PathVariable Long taskId) {
        return ResponseEntity.ok(tasks.remove(p, id, taskId));
    }

    private static PageRequest pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
    }
}
