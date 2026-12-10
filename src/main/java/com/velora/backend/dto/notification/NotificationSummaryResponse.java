package com.velora.backend.dto.notification;

/** Counts for the admin Notifications cards. Exact, computed over everything, not over one page. */
public record NotificationSummaryResponse(
        /** This admin's unread notifications. */
        long unread,
        /** Urgent bookings still waiting for a professional. */
        long urgentAwaitingAssignment,
        /** Of those, how many are already past the dispatch window. */
        long urgentOverdue,
        /** The dispatch window, in minutes, that "overdue" and slaDueAt use. */
        long urgentSlaMinutes,
        /** Bookings back in the pool because the assigned professional declined, not yet assigned again. */
        long pendingReassignments,
        /** This admin's cancellation alerts created today (in the requested zone). */
        long cancellationsToday
) {
}
