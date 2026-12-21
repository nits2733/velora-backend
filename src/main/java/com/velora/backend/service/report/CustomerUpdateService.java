package com.velora.backend.service.report;

import com.velora.backend.dto.report.CustomerProgressUpdateResponse;
import com.velora.backend.dto.report.CustomerUpdateResponse;
import com.velora.backend.dto.report.SaveCustomerUpdateRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.report.CustomerUpdate;
import com.velora.backend.entity.report.DailyReport;
import com.velora.backend.entity.report.DailyReportMedia;
import com.velora.backend.entity.report.ReportMediaType;
import com.velora.backend.entity.report.ReportStatus;
import com.velora.backend.entity.report.UpdateStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.report.ReportMapper;
import com.velora.backend.repository.project.ProjectRepository;
import com.velora.backend.repository.report.CustomerUpdateRepository;
import com.velora.backend.repository.report.DailyReportRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.service.notification.NotificationService;
import com.velora.backend.util.PageResponse;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The customer-facing update. Admin writes it separately from an APPROVED internal report, picks which photographs to
 * show, and publishes it. The customer response type has no field for workers, attendance, shortages or issues, so
 * none of that can leak. Videos are never part of a customer update.
 */
@Service
@RequiredArgsConstructor
public class CustomerUpdateService {

    private final CustomerUpdateRepository updateRepository;
    private final DailyReportRepository reportRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final ReportMapper mapper;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    @Transactional
    public CustomerUpdateResponse create(UserPrincipal actor, Long projectId, SaveCustomerUpdateRequest request) {
        requireReviewer(actor);
        if (request.reportId() == null) {
            throw new IllegalArgumentException("reportId is required");
        }
        projectRepository.findWithLockById(projectId).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        DailyReport report = reportRepository.findById(request.reportId()).orElseThrow(() -> new ResourceNotFoundException("Daily report not found"));
        if (!report.getProject().getId().equals(projectId)) {
            throw new ResourceNotFoundException("Daily report not found");
        }
        if (report.getStatus() != ReportStatus.APPROVED) {
            throw new InvalidStateTransitionException("A customer update can only be written from an approved report");
        }
        if (updateRepository.findByReportId(report.getId()).isPresent()) {
            throw new DuplicateResourceException("This report already has a customer update");
        }
        CustomerUpdate u = CustomerUpdate.builder().project(report.getProject()).report(report)
                .createdBy(userRepository.getReferenceById(actor.getId())).build();
        fill(u, report, request);
        u = updateRepository.saveAndFlush(u);
        auditLogService.record(AuditAction.CUSTOMER_UPDATE_CHANGED, "CustomerUpdate", u.getId(), "Drafted a customer update for " + report.getProject().getProjectCode());
        return mapper.toResponse(u);
    }

    @Transactional
    public CustomerUpdateResponse update(UserPrincipal actor, Long updateId, SaveCustomerUpdateRequest request) {
        requireReviewer(actor);
        CustomerUpdate u = load(updateId);
        if (u.getStatus() == UpdateStatus.PUBLISHED) {
            throw new InvalidStateTransitionException("Withdraw a published update before changing it");
        }
        fill(u, u.getReport(), request);
        updateRepository.flush();
        return mapper.toResponse(u);
    }

    @Transactional
    public CustomerUpdateResponse publish(UserPrincipal actor, Long updateId) {
        requireReviewer(actor);
        CustomerUpdate u = load(updateId);
        projectRepository.findWithLockById(u.getProject().getId());
        if (u.getStatus() == UpdateStatus.PUBLISHED) {
            throw new InvalidStateTransitionException("This update is already published");
        }
        u.setStatus(UpdateStatus.PUBLISHED);
        u.setPublishedBy(userRepository.getReferenceById(actor.getId()));
        u.setPublishedAt(Instant.now());
        updateRepository.flush();
        auditLogService.record(AuditAction.CUSTOMER_UPDATE_CHANGED, "CustomerUpdate", u.getId(), "Published a customer update for " + u.getProject().getProjectCode());
        notificationService.create(u.getProject().getBooking().getCustomer(), NotificationType.PROJECT_UPDATE_PUBLISHED,
                "New progress update on your project", u.getSummary().length() > 140 ? u.getSummary().substring(0, 140) + "..." : u.getSummary(),
                u.getProject().getBooking().getId());
        return mapper.toResponse(u);
    }

    @Transactional
    public CustomerUpdateResponse withdraw(UserPrincipal actor, Long updateId) {
        requireReviewer(actor);
        CustomerUpdate u = load(updateId);
        if (u.getStatus() != UpdateStatus.PUBLISHED) {
            throw new InvalidStateTransitionException("Only a published update can be withdrawn");
        }
        u.setStatus(UpdateStatus.WITHDRAWN);
        updateRepository.flush();
        auditLogService.record(AuditAction.CUSTOMER_UPDATE_CHANGED, "CustomerUpdate", u.getId(), "Withdrew a customer update for " + u.getProject().getProjectCode());
        return mapper.toResponse(u);
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerUpdateResponse> listForProject(UserPrincipal actor, Long projectId, Pageable pageable) {
        if (!(actor.isInternal() && (actor.hasPermission(Permission.REVIEW_DAILY_REPORTS) || actor.hasPermission(Permission.CREATE_PROJECTS)
                || actor.hasPermission(Permission.VIEW_ALL_PROJECTS)))) {
            throw new UnauthorizedActionException("You may not view customer updates");
        }
        return PageResponse.from(updateRepository.findByProjectId(projectId, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "id"))).map(mapper::toResponse));
    }

    /** The customer's published updates for their own request; anything else is a 404. */
    @Transactional(readOnly = true)
    public PageResponse<CustomerProgressUpdateResponse> forCustomer(Long customerId, Long bookingId, Pageable pageable) {
        Project p = projectRepository.findByBookingId(bookingId)
                .filter(x -> x.getBooking().getCustomer().getId().equals(customerId))
                .orElseThrow(() -> new ResourceNotFoundException("No project found for request: " + bookingId));
        return PageResponse.from(updateRepository.findByProjectIdAndStatus(p.getId(), UpdateStatus.PUBLISHED,
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "publishedAt"))).map(mapper::toCustomer));
    }

    private void fill(CustomerUpdate u, DailyReport report, SaveCustomerUpdateRequest q) {
        u.setSummary(q.summary().trim());
        u.setProgressLabel(q.progressLabel() == null || q.progressLabel().isBlank() ? null : q.progressLabel().trim());
        Set<DailyReportMedia> chosen = new LinkedHashSet<>();
        for (Long id : q.photoIds() == null ? List.<Long>of() : q.photoIds()) {
            DailyReportMedia m = report.getMedia().stream().filter(x -> x.getId().equals(id)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Photo " + id + " does not belong to this report"));
            if (m.getMediaType() != ReportMediaType.PHOTO) {
                throw new IllegalArgumentException("Only photographs can be shown to a customer");
            }
            chosen.add(m);
        }
        u.getPhotos().clear();
        u.getPhotos().addAll(chosen);
    }

    private CustomerUpdate load(Long id) {
        return updateRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Customer update not found"));
    }

    private static void requireReviewer(UserPrincipal a) {
        if (!DailyReportService.isReviewer(a)) {
            throw new UnauthorizedActionException("You may not write or publish customer updates");
        }
    }
}
