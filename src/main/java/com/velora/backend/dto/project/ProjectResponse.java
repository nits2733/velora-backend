package com.velora.backend.dto.project;

import com.velora.backend.entity.project.ProjectStatus;
import com.velora.backend.entity.project.SupervisorRole;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * INTERNAL view of a project, for staff. Commercial figures ({@code quotation.totalAmount}, line amounts) are only
 * filled in for staff who may see commercial data; a supervisor sees the scope without prices.
 */
public record ProjectResponse(
        Long id,
        String projectCode,
        ProjectStatus status,
        String description,
        Customer customer,
        Enquiry enquiry,
        Quotation quotation,
        List<Supervisor> supervisors,
        Person primarySupervisor,
        LocalDate plannedStartDate,
        LocalDate plannedEndDate,
        Instant createdAt,
        Person createdBy,
        Readiness readiness,
        Payment payment,
        Delay delay,
        List<Task> tasks,
        /** The viewing supervisor's own role on this project, if they are one. */
        SupervisorRole myRole
) {
    public record Person(Long id, String name) {
    }
    public record Customer(Long id, String name, String phone) {
    }
    public record Enquiry(Long bookingId, String categoryName, String location, String notes) {
    }
    /** The accepted commercial basis. {@code revision} is the revision that was accepted; it can no longer change. */
    public record Quotation(Long id, String number, int revision, BigDecimal totalAmount, List<ScopeLine> approvedScope) {
    }
    public record ScopeLine(String description, BigDecimal quantity, String unit, BigDecimal amount) {
    }
    public record Supervisor(Long userId, String name, SupervisorRole role, Instant assignedAt, String assignedByName) {
    }
    /** Why the project may or may not start. {@code blockers} is empty exactly when it can start. */
    public record Readiness(boolean readyForExecution, List<String> blockers) {
    }
    /** {@code PENDING}: no verified payment and no exception. {@code EXCEPTION}: a Director authorised starting without it. */
    public record Payment(String advanceCondition, String exceptionReason, Person exceptionBy, Instant exceptionAt) {
    }
    public record Delay(boolean delayed, List<String> reasons) {
    }
    public record Task(Long id, String title, LocalDate deadline, Person responsible, boolean completed, Instant completedAt,
                       Person completedBy, boolean overdue) {
    }
}
