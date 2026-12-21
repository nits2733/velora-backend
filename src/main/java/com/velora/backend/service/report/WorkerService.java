package com.velora.backend.service.report;

import com.velora.backend.dto.report.WorkerRequest;
import com.velora.backend.dto.report.WorkerResponse;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.workforce.Worker;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.report.ReportMapper;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.repository.workforce.WorkerRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.util.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Worker records: managed by workforce managers, readable (active only) by supervisors who record attendance. */
@Service
@RequiredArgsConstructor
public class WorkerService {

    private final WorkerRepository workerRepository;
    private final UserRepository userRepository;
    private final ReportMapper mapper;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public PageResponse<WorkerResponse> list(UserPrincipal actor, boolean activeOnly, Pageable pageable) {
        boolean manager = manages(actor);
        if (!manager && !(actor.isInternal() && actor.hasPermission(Permission.SUPERVISE_PROJECTS))) {
            throw new UnauthorizedActionException("You may not view worker records");
        }
        PageRequest page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("fullName").ascending().and(Sort.by("id")));
        // A supervisor only ever needs the people who can currently be put on a report.
        return PageResponse.from((activeOnly || !manager ? workerRepository.findByActiveTrue(page) : workerRepository.findAll(page)).map(mapper::toResponse));
    }

    @Transactional
    public WorkerResponse create(UserPrincipal actor, WorkerRequest request) {
        requireManage(actor);
        Worker w = workerRepository.save(Worker.builder().fullName(request.fullName().trim()).workerType(request.workerType())
                .trade(request.trade().trim()).createdBy(userRepository.getReferenceById(actor.getId())).build());
        auditLogService.record(AuditAction.WORKER_CHANGED, "Worker", w.getId(), "Added worker " + w.getFullName());
        return mapper.toResponse(w);
    }

    @Transactional
    public WorkerResponse update(UserPrincipal actor, Long id, WorkerRequest request) {
        requireManage(actor);
        Worker w = load(id);
        w.setFullName(request.fullName().trim());
        w.setWorkerType(request.workerType());
        w.setTrade(request.trade().trim());
        auditLogService.record(AuditAction.WORKER_CHANGED, "Worker", w.getId(), "Changed worker " + w.getFullName());
        return mapper.toResponse(w);
    }

    /** Workers are deactivated, never deleted: old reports keep pointing at them. */
    @Transactional
    public WorkerResponse setActive(UserPrincipal actor, Long id, boolean active) {
        requireManage(actor);
        Worker w = load(id);
        w.setActive(active);
        auditLogService.record(AuditAction.WORKER_CHANGED, "Worker", w.getId(), (active ? "Reactivated " : "Deactivated ") + w.getFullName());
        return mapper.toResponse(w);
    }

    private Worker load(Long id) {
        return workerRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Worker not found"));
    }

    private static boolean manages(UserPrincipal a) {
        return a.isInternal() && a.hasPermission(Permission.MANAGE_WORKFORCE);
    }

    private static void requireManage(UserPrincipal a) {
        if (!manages(a)) {
            throw new UnauthorizedActionException("You may not manage worker records");
        }
    }
}
