package com.velora.backend.repository.sitevisit;

import com.velora.backend.entity.sitevisit.SiteVisit;
import com.velora.backend.entity.sitevisit.SiteVisitStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SiteVisitRepository extends JpaRepository<SiteVisit, Long> {

    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.category", "visitor"})
    Page<SiteVisit> findAllBy(Pageable pageable);

    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.category", "visitor"})
    Page<SiteVisit> findByStatus(SiteVisitStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.category", "visitor"})
    Page<SiteVisit> findByVisitorId(Long visitorId, Pageable pageable);

    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.category", "visitor"})
    Page<SiteVisit> findByVisitorIdAndStatus(Long visitorId, SiteVisitStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.category", "visitor"})
    List<SiteVisit> findByBookingIdOrderByScheduledAtDesc(Long bookingId);

    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.category", "visitor"})
    Optional<SiteVisit> findWithDetailsById(Long id);

    boolean existsByBookingIdAndStatus(Long bookingId, SiteVisitStatus status);
}
