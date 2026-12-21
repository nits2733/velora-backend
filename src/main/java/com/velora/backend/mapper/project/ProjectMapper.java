package com.velora.backend.mapper.project;

import com.velora.backend.dto.project.ProjectHistoryResponse;
import com.velora.backend.dto.project.ProjectResponse;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.project.ProjectEvent;
import com.velora.backend.entity.project.ProjectPlanTask;
import com.velora.backend.entity.project.ProjectSupervisor;
import com.velora.backend.entity.project.SupervisorRole;
import com.velora.backend.entity.quotation.LineKind;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.user.User;
import com.velora.backend.mapper.commercial.CommercialQuotationMapper;
import com.velora.backend.service.project.ProjectRules;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class ProjectMapper {

    /** Everything the response needs besides the project itself, gathered by the service. */
    public record Context(List<ProjectSupervisor> activeSupervisors, List<ProjectPlanTask> tasks, boolean advanceConditionMet,
                          boolean commercialVisible, Long viewerId, LocalDate today) {
    }

    public ProjectResponse toResponse(Project p, Context c) {
        ProjectSupervisor primary = c.activeSupervisors().stream().filter(s -> s.getRole() == SupervisorRole.PRIMARY).findFirst().orElse(null);
        var customer = p.getBooking().getCustomer();
        var blockers = p.getStatus() == com.velora.backend.entity.project.ProjectStatus.SETUP
                ? ProjectRules.startBlockers(primary != null, c.advanceConditionMet()) : List.<String>of();
        var tasks = c.tasks().stream().map(t -> new ProjectResponse.Task(t.getId(), t.getTitle(), t.getDeadline(), person(t.getResponsible()),
                t.isCompleted(), t.getCompletedAt(), person(t.getCompletedBy()), !t.isCompleted() && c.today().isAfter(t.getDeadline()))).toList();
        var delay = ProjectRules.delayReasons(p.getStatus(), p.getPlannedEndDate(),
                c.tasks().stream().map(t -> new ProjectRules.TaskView(t.getTitle(), t.getDeadline(), t.isCompleted())).toList(), c.today());
        SupervisorRole mine = c.activeSupervisors().stream().filter(s -> s.getUser().getId().equals(c.viewerId()))
                .map(ProjectSupervisor::getRole).findFirst().orElse(null);
        return new ProjectResponse(p.getId(), p.getProjectCode(), p.getStatus(), p.getDescription(),
                new ProjectResponse.Customer(customer.getId(), customer.getFullName(), customer.getPhone()),
                new ProjectResponse.Enquiry(p.getBooking().getId(), p.getBooking().getCategory() == null ? null : p.getBooking().getCategory().getName(),
                        p.getBooking().getLocation(), p.getBooking().getNotes()),
                quotation(p, c.commercialVisible()),
                c.activeSupervisors().stream().map(s -> new ProjectResponse.Supervisor(s.getUser().getId(), s.getUser().getFullName(), s.getRole(),
                        s.getAssignedAt(), s.getAssignedBy() == null ? null : s.getAssignedBy().getFullName())).toList(),
                primary == null ? null : person(primary.getUser()),
                p.getPlannedStartDate(), p.getPlannedEndDate(), p.getCreatedAt(), person(p.getCreatedBy()),
                new ProjectResponse.Readiness(p.getStatus() == com.velora.backend.entity.project.ProjectStatus.SETUP && blockers.isEmpty(), blockers),
                new ProjectResponse.Payment(p.getAdvanceExceptionAt() != null ? "EXCEPTION" : c.advanceConditionMet() ? "SATISFIED" : "PENDING",
                        p.getAdvanceExceptionReason(), person(p.getAdvanceExceptionBy()), p.getAdvanceExceptionAt()),
                new ProjectResponse.Delay(!delay.isEmpty(), delay), tasks, mine);
    }

    private static ProjectResponse.Quotation quotation(Project p, boolean commercial) {
        Quotation q = p.getQuotation();
        var scope = q.getLineItems().stream()
                .filter(l -> commercial || l.getKind() == LineKind.ITEM)
                .map(l -> new ProjectResponse.ScopeLine(l.getDescription(), l.getQuantity(), l.getUnit(), commercial ? l.getAmount() : null)).toList();
        return new ProjectResponse.Quotation(q.getId(), CommercialQuotationMapper.number(q.getId()), p.getQuotationRevision(),
                commercial ? q.getTotalAmount() : null, scope);
    }

    public ProjectHistoryResponse toHistory(List<ProjectEvent> events, List<ProjectSupervisor> assignments) {
        return new ProjectHistoryResponse(
                events.stream().map(e -> new ProjectHistoryResponse.Event(e.getId(), e.getEventType(),
                        e.getActor() == null ? null : e.getActor().getId(), e.getActor() == null ? null : e.getActor().getFullName(),
                        e.getNote(), e.getCreatedAt())).toList(),
                assignments.stream().map(a -> new ProjectHistoryResponse.Assignment(a.getUser().getId(), a.getUser().getFullName(), a.getRole(),
                        a.getAssignedAt(), a.getAssignedBy() == null ? null : a.getAssignedBy().getFullName(), a.getEndedAt(),
                        a.getEndedBy() == null ? null : a.getEndedBy().getFullName(), a.getEndReason())).toList());
    }

    private static ProjectResponse.Person person(User u) {
        return u == null ? null : new ProjectResponse.Person(u.getId(), u.getFullName());
    }
}
