package com.velora.backend.service.project;

import com.velora.backend.entity.project.ProjectStatus;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** The project rules that need no framework, so they can be tested directly. */
public final class ProjectRules {

    private ProjectRules() {
    }

    public record TaskView(String title, LocalDate deadline, boolean completed) {
    }

    /**
     * A project is delayed when today is after its planned end date, or any incomplete task is past its deadline.
     * A missed daily report is deliberately not a trigger. A cancelled project is never delayed.
     */
    public static List<String> delayReasons(ProjectStatus status, LocalDate plannedEnd, Collection<TaskView> tasks, LocalDate today) {
        List<String> reasons = new ArrayList<>();
        if (status == ProjectStatus.CANCELLED) {
            return reasons;
        }
        if (plannedEnd != null && today.isAfter(plannedEnd)) {
            reasons.add("Planned end date " + plannedEnd + " has passed");
        }
        for (TaskView t : tasks) {
            if (!t.completed() && today.isAfter(t.deadline())) {
                reasons.add("Task \"" + t.title() + "\" was due " + t.deadline());
            }
        }
        return reasons;
    }

    /** What still stops a SETUP project from starting. Empty means it may start. */
    public static List<String> startBlockers(boolean hasPrimarySupervisor, boolean advanceConditionMet) {
        List<String> blockers = new ArrayList<>();
        if (!hasPrimarySupervisor) {
            blockers.add("A primary supervisor has not been assigned");
        }
        if (!advanceConditionMet) {
            blockers.add("The initial payment condition is not met: no verified payment and no authorised exception");
        }
        return blockers;
    }
}
