package com.velora.backend.mapper.sitevisit;

import com.velora.backend.dto.sitevisit.CustomerSiteVisitResponse;
import com.velora.backend.dto.sitevisit.EnquirySummaryResponse;
import com.velora.backend.dto.sitevisit.SiteVisitListItemResponse;
import com.velora.backend.dto.sitevisit.SiteVisitResponse;
import com.velora.backend.dto.sitevisit.VisitorOptionResponse;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.sitevisit.SiteVisit;
import com.velora.backend.entity.user.User;
import org.springframework.stereotype.Component;

@Component
public class SiteVisitMapper {

    public SiteVisitResponse toResponse(SiteVisit v) {
        Booking b = v.getBooking();
        return new SiteVisitResponse(
                v.getId(), b.getId(), b.getCustomer().getFullName(), b.getCustomer().getPhone(),
                b.getCategory() == null ? null : b.getCategory().getName(), b.getLocation(),
                v.getVisitor().getId(), v.getVisitor().getFullName(), v.getScheduledAt(), v.getStatus(),
                v.getCustomerRequirements(), v.getInspectionReport(), v.getTechnicalHandoff(),
                v.getCancellationReason(), v.getCompletedAt(),
                v.getMeasurements().stream().map(m -> new SiteVisitResponse.Measurement(
                        m.getId(), m.getAreaLabel(), m.getLength(), m.getWidth(), m.getHeight(), m.getUnit(),
                        m.getNotes())).toList(),
                v.getMedia().stream().map(m -> new SiteVisitResponse.Media(
                        m.getId(), m.getMediaType(), m.getUrl(), m.getCaption(), m.getCreatedAt())).toList(),
                v.getCreatedAt());
    }

    public SiteVisitListItemResponse toListItem(SiteVisit v) {
        Booking b = v.getBooking();
        return new SiteVisitListItemResponse(v.getId(), b.getId(), b.getCustomer().getFullName(),
                b.getCategory() == null ? null : b.getCategory().getName(), b.getLocation(),
                v.getVisitor().getId(), v.getVisitor().getFullName(), v.getScheduledAt(), v.getStatus());
    }

    /** The only shape a customer ever receives. */
    public CustomerSiteVisitResponse toCustomerView(SiteVisit v) {
        return new CustomerSiteVisitResponse(v.getId(), v.getScheduledAt(), v.getVisitor().getFullName(), v.getStatus());
    }

    public EnquirySummaryResponse toEnquirySummary(Booking b) {
        return new EnquirySummaryResponse(b.getId(), b.getCustomer().getFullName(), b.getCustomer().getPhone(),
                b.getCategory() == null ? null : b.getCategory().getName(), b.getLocation(), b.getStatus());
    }

    public VisitorOptionResponse toVisitorOption(User u) {
        return new VisitorOptionResponse(u.getId(), u.getFullName(), u.getEmail());
    }
}
