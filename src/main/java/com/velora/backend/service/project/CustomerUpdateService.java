package com.velora.backend.service.project;

import com.velora.backend.dto.project.CustomerProgressUpdateResponse;
import com.velora.backend.dto.project.CustomerUpdateResponse;
import com.velora.backend.dto.project.SaveCustomerUpdateRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.project.CustomerUpdate;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.project.UpdatePhoto;
import com.velora.backend.entity.project.UpdateStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.project.CustomerUpdateMapper;
import com.velora.backend.repository.project.CustomerUpdateRepository;
import com.velora.backend.repository.project.ProjectRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.service.media.ImageUrlPolicy;
import com.velora.backend.service.notification.NotificationService;
import com.velora.backend.util.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The customer-facing progress update. Admin writes it directly on the project, optionally attaches photographs
 * uploaded through the app, and publishes it. The customer response type has no field for staff, workers or internal
 * notes, so none of that can leak. Videos are never part of a customer update.
 */
@Service
@RequiredArgsConstructor
public class CustomerUpdateService {

    private final CustomerUpdateRepository updateRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final CustomerUpdateMapper mapper;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final ImageUrlPolicy imageUrlPolicy;

    @Transactional
    public CustomerUpdateResponse create(UserPrincipal actor, Long projectId, SaveCustomerUpdateRequest request) {
        requireAuthor(actor);
        Project project = projectRepository.findWithLockById(projectId).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        CustomerUpdate u = CustomerUpdate.builder().project(project).createdBy(userRepository.getReferenceById(actor.getId())).build();
        fill(u, request);
        u = updateRepository.saveAndFlush(u);
        auditLogService.record(AuditAction.CUSTOMER_UPDATE_CHANGED, "CustomerUpdate", u.getId(), "Drafted a customer update for " + project.getProjectCode());
        return mapper.toResponse(u);
    }

    @Transactional
    public CustomerUpdateResponse update(UserPrincipal actor, Long updateId, SaveCustomerUpdateRequest request) {
        requireAuthor(actor);
        CustomerUpdate u = load(updateId);
        if (u.getStatus() == UpdateStatus.PUBLISHED) {
            throw new InvalidStateTransitionException("Withdraw a published update before changing it");
        }
        fill(u, request);
        updateRepository.flush();
        return mapper.toResponse(u);
    }

    @Transactional
    public CustomerUpdateResponse publish(UserPrincipal actor, Long updateId) {
        requireAuthor(actor);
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
        requireAuthor(actor);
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
        if (!(actor.isInternal() && (actor.hasPermission(Permission.CREATE_PROJECTS) || actor.hasPermission(Permission.VIEW_ALL_PROJECTS)))) {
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

    private void fill(CustomerUpdate u, SaveCustomerUpdateRequest q) {
        u.setSummary(q.summary().trim());
        u.setProgressLabel(q.progressLabel() == null || q.progressLabel().isBlank() ? null : q.progressLabel().trim());
        LocalDate date = q.updateDate() == null ? LocalDate.now() : q.updateDate();
        if (date.isAfter(LocalDate.now().plusDays(1))) {
            throw new IllegalArgumentException("updateDate cannot be in the future");
        }
        u.setUpdateDate(date);
        List<UpdatePhoto> photos = new ArrayList<>();
        for (SaveCustomerUpdateRequest.Photo p : q.photos() == null ? List.<SaveCustomerUpdateRequest.Photo>of() : q.photos()) {
            imageUrlPolicy.requireOwnImage(p.url(), "photo url");
            photos.add(new UpdatePhoto(p.url().trim(), p.phase()));
        }
        u.getPhotos().clear();
        u.getPhotos().addAll(photos);
    }

    private CustomerUpdate load(Long id) {
        return updateRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Customer update not found"));
    }

    private static void requireAuthor(UserPrincipal a) {
        if (!(a.isInternal() && a.hasPermission(Permission.CREATE_PROJECTS))) {
            throw new UnauthorizedActionException("You may not write or publish customer updates");
        }
    }
}
