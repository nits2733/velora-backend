package com.velora.backend.service.project;

import com.velora.backend.entity.project.ProjectStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProjectRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);

    @Test
    void notDelayedWhenOnTime() {
        var tasks = List.of(new ProjectRules.TaskView("Paint", TODAY, false), new ProjectRules.TaskView("Tile", TODAY.plusDays(3), false));
        assertThat(ProjectRules.delayReasons(ProjectStatus.IN_PROGRESS, TODAY, tasks, TODAY)).isEmpty();
    }

    @Test
    void delayedWhenPlannedEndHasPassed() {
        assertThat(ProjectRules.delayReasons(ProjectStatus.IN_PROGRESS, TODAY.minusDays(1), List.of(), TODAY)).hasSize(1);
    }

    @Test
    void delayedWhenAnIncompleteTaskIsPastItsDeadline() {
        var tasks = List.of(new ProjectRules.TaskView("Paint", TODAY.minusDays(1), false));
        assertThat(ProjectRules.delayReasons(ProjectStatus.IN_PROGRESS, TODAY.plusDays(30), tasks, TODAY)).hasSize(1);
    }

    @Test
    void aCompletedLateTaskDoesNotDelay() {
        var tasks = List.of(new ProjectRules.TaskView("Paint", TODAY.minusDays(5), true));
        assertThat(ProjectRules.delayReasons(ProjectStatus.IN_PROGRESS, TODAY.plusDays(30), tasks, TODAY)).isEmpty();
    }

    @Test
    void aCancelledProjectIsNeverDelayed() {
        var tasks = List.of(new ProjectRules.TaskView("Paint", TODAY.minusDays(5), false));
        assertThat(ProjectRules.delayReasons(ProjectStatus.CANCELLED, TODAY.minusDays(9), tasks, TODAY)).isEmpty();
    }

    @Test
    void startNeedsBothAPrimarySupervisorAndThePaymentCondition() {
        assertThat(ProjectRules.startBlockers(false, false)).hasSize(2);
        assertThat(ProjectRules.startBlockers(true, false)).singleElement().asString().contains("payment");
        assertThat(ProjectRules.startBlockers(false, true)).singleElement().asString().contains("primary supervisor");
        assertThat(ProjectRules.startBlockers(true, true)).isEmpty();
    }
}
