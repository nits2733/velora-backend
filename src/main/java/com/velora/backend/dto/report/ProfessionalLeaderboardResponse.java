package com.velora.backend.dto.report;

import java.math.BigDecimal;
import java.util.List;

public record ProfessionalLeaderboardResponse(
        List<Row> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last,
        /** Every approved, active professional, whatever the filters (the "of 148" in "Top 6 of 148"). */
        long totalActiveProfessionals
) {

    /**
     * {@code rating} is the all-time profile average. {@code jobsCompleted} / {@code jobsAssigned} are counted in the
     * window; {@code jobsAssigned} includes assignments the professional declined (unless filtering by category).
     * {@code completionRate} = completed ÷ assigned, capped at 100, null when nothing was assigned.
     */
    public record Row(Long professionalId, String name, String primaryCategory, String city, BigDecimal rating,
                      int ratingCount, long jobsCompleted, long jobsAssigned, BigDecimal completionRate,
                      long declineCount) {
    }
}
