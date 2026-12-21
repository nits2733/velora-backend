package com.velora.backend.dto.quotation;

import com.velora.backend.dto.estimate.EstimateInputResponse;
import com.velora.backend.dto.sitevisit.SiteVisitListItemResponse;
import com.velora.backend.entity.booking.BookingStatus;

import java.util.List;

/** Everything an Admin needs open at once to prepare a quotation for one request. Internal. */
public record QuotationWorkspaceResponse(
        Long bookingId,
        String customerName,
        String customerPhone,
        String categoryName,
        String location,
        String requestNotes,
        BookingStatus bookingStatus,
        List<SiteVisitListItemResponse> siteVisits,
        boolean siteVisitCompleted,
        List<EstimateInputResponse> estimateInputs,
        CommercialQuotationResponse quotation,
        List<String> unconfiguredLimits
) {
}
