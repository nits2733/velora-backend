package com.velora.backend.repository.booking;

import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.quotation.QuotationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * Every paged finder below loads the booking's customer, professional (with their profile) and category
 * (with its parent) in the same query. The list mappers read all of them for each row, and without this
 * each row cost several extra round trips - tens of seconds for one page over a remote database.
 */
public interface BookingRepository extends JpaRepository<Booking, Long>, JpaSpecificationExecutor<Booking>, BookingReportQueries {

    /**
     * Takes a row lock (SELECT ... FOR UPDATE) held until the surrounding transaction ends. Called first by the
     * state-changing booking and quotation operations so two of them on the same booking run one after the
     * other instead of both acting on the state they read. The result is not needed; the entity it loads is.
     */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    java.util.Optional<Booking> findWithLockById(Long id);

    String CUSTOMER = "customer";
    /** The inverse one-to-one on User is always loaded eagerly, so every user loaded separately costs one extra query. */
    String CUSTOMER_PROFILE = "customer.professionalProfile";
    String PROFESSIONAL = "professional";
    String PROFESSIONAL_PROFILE = "professional.professionalProfile";
    String CATEGORY = "category";
    String CATEGORY_PARENT = "category.parent";

    @Override
    @EntityGraph(attributePaths = {CUSTOMER, CUSTOMER_PROFILE, PROFESSIONAL, PROFESSIONAL_PROFILE, CATEGORY, CATEGORY_PARENT})
    Page<Booking> findAll(Specification<Booking> spec, Pageable pageable);

    @EntityGraph(attributePaths = {CUSTOMER, CUSTOMER_PROFILE, PROFESSIONAL, PROFESSIONAL_PROFILE, CATEGORY, CATEGORY_PARENT})
    Page<Booking> findByCustomerId(Long customerId, Pageable pageable);

    @EntityGraph(attributePaths = {CUSTOMER, CUSTOMER_PROFILE, PROFESSIONAL, PROFESSIONAL_PROFILE, CATEGORY, CATEGORY_PARENT})
    Page<Booking> findByCustomerIdAndStatusIn(Long customerId, Collection<BookingStatus> statuses, Pageable pageable);

    @EntityGraph(attributePaths = {CUSTOMER, CUSTOMER_PROFILE, PROFESSIONAL, PROFESSIONAL_PROFILE, CATEGORY, CATEGORY_PARENT})
    Page<Booking> findByProfessionalId(Long professionalId, Pageable pageable);

    @EntityGraph(attributePaths = {CUSTOMER, CUSTOMER_PROFILE, PROFESSIONAL, PROFESSIONAL_PROFILE, CATEGORY, CATEGORY_PARENT})
    Page<Booking> findByProfessionalIdAndStatusIn(Long professionalId, Collection<BookingStatus> statuses, Pageable pageable);

    /** A customer's bookings that have a quotation waiting for their answer, in one of {@code statuses}. */
    @EntityGraph(attributePaths = {CUSTOMER, CUSTOMER_PROFILE, PROFESSIONAL, PROFESSIONAL_PROFILE, CATEGORY, CATEGORY_PARENT})
    @Query("""
            select b from Booking b
            where b.customer.id = :customerId
              and b.status in :statuses
              and exists (select 1 from Quotation q where q.booking = b and q.status = :quotationStatus)
            """)
    Page<Booking> findAwaitingQuotationResponse(@Param("customerId") Long customerId,
                                                @Param("statuses") Collection<BookingStatus> statuses,
                                                @Param("quotationStatus") QuotationStatus quotationStatus,
                                                Pageable pageable);

    @Query("select b.status as status, count(b) as total from Booking b where b.customer.id = :userId group by b.status")
    List<StatusCount> countByCustomerGroupedByStatus(@Param("userId") Long userId);

    @Query("select b.status as status, count(b) as total from Booking b where b.professional.id = :userId group by b.status")
    List<StatusCount> countByProfessionalGroupedByStatus(@Param("userId") Long userId);

    /** The admin's platform-wide totals: one query instead of one count per status. */
    @Query("select b.status as status, count(b) as total from Booking b group by b.status")
    List<StatusCount> countAllGroupedByStatus();

    /** One row of {@code GROUP BY status}. */
    interface StatusCount {
        BookingStatus getStatus();

        long getTotal();
    }

    /**
     * Read-only GROUP BY projections for the admin's customer screens (same kind as the status counts above):
     * what each customer has booked, in one query for any number of customers.
     */
    @Query("""
            select b.customer.id as customerId, count(b) as total,
                   sum(case when b.status = :cancelled then 1 else 0 end) as cancelled,
                   max(b.createdAt) as lastAt
            from Booking b
            where b.customer.id in :customerIds
            group by b.customer.id
            """)
    List<CustomerBookingStats> bookingStatsForCustomers(@Param("customerIds") Collection<Long> customerIds,
                                                        @Param("cancelled") BookingStatus cancelled);

    interface CustomerBookingStats {
        Long getCustomerId();

        long getTotal();

        Long getCancelled();

        Instant getLastAt();
    }

    /** Newest first, so the first row per customer is their latest booking location. */
    @Query("""
            select b.customer.id as customerId, b.location as location
            from Booking b
            where b.customer.id in :customerIds and b.location is not null
            order by b.createdAt desc, b.id desc
            """)
    List<CustomerLocation> locationsForCustomers(@Param("customerIds") Collection<Long> customerIds);

    interface CustomerLocation {
        Long getCustomerId();

        String getLocation();
    }

    /** How many bookings point at each of these portfolio items, and how many of those are still open. */
    @Query("""
            select b.portfolioItem.id as portfolioItemId, count(b) as total,
                   sum(case when b.status in :openStatuses then 1 else 0 end) as open
            from Booking b
            where b.portfolioItem.id in :portfolioItemIds
            group by b.portfolioItem.id
            """)
    List<PortfolioReferenceCount> referenceCountsForPortfolioItems(
            @Param("portfolioItemIds") Collection<Long> portfolioItemIds,
            @Param("openStatuses") Collection<BookingStatus> openStatuses);

    interface PortfolioReferenceCount {
        Long getPortfolioItemId();

        long getTotal();

        Long getOpen();
    }

    /** Open bookings that reference some portfolio item. */
    long countByPortfolioItemIsNotNullAndStatusIn(Collection<BookingStatus> statuses);

    /** Every portfolio item that at least one booking (in any state) references: none of these can be deleted. */
    @Query("select distinct b.portfolioItem.id from Booking b where b.portfolioItem is not null")
    List<Long> referencedPortfolioItemIds();

    /** Which customers booked anything in {@code [from, before)}. */
    @Query("select distinct b.customer.id from Booking b where b.createdAt >= :from and b.createdAt < :before")
    List<Long> customerIdsWithBookingsBetween(@Param("from") Instant from, @Param("before") Instant before);

    @EntityGraph(attributePaths = {CUSTOMER, CUSTOMER_PROFILE, PROFESSIONAL, PROFESSIONAL_PROFILE, CATEGORY, CATEGORY_PARENT})
    Page<Booking> findByStatus(BookingStatus status, Pageable pageable);

    long countByStatus(BookingStatus status);

    long countByCustomerId(Long customerId);

    List<Booking> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant before);

    long countByProfessionalIdAndStatusIn(Long professionalId, Collection<BookingStatus> statuses);

    boolean existsByCustomerIdAndStatusIn(Long customerId, Collection<BookingStatus> statuses);

    boolean existsByProfessionalIdAndStatusIn(Long professionalId, Collection<BookingStatus> statuses);

    boolean existsByCategoryId(Long categoryId);

    /** Rows for the notification feed: the category is needed for the chip, everything else is on the booking. */
    @EntityGraph(attributePaths = {CATEGORY})
    List<Booking> findWithCategoryByIdIn(Collection<Long> ids);

    long countByUrgentTrueAndStatus(BookingStatus status);

    long countByUrgentTrueAndStatusAndCreatedAtBefore(BookingStatus status, Instant before);

    /** Urgent requests that blew the SLA and have not been alerted about yet. */
    List<Booking> findByUrgentTrueAndStatusAndCreatedAtBeforeAndSlaAlertSentAtIsNull(BookingStatus status, Instant before);


    boolean existsByPortfolioItemId(Long portfolioItemId);
}
