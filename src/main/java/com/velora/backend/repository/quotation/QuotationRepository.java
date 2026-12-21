package com.velora.backend.repository.quotation;

import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface QuotationRepository extends JpaRepository<Quotation, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<Quotation> {
    Optional<Quotation> findByBookingId(Long bookingId);

    /** Quotations waiting for a Director decision, oldest request first. */
    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.category", "approvalRequestedBy", "preparedBy"})
    List<Quotation> findByApprovalStatusOrderByApprovalRequestedAtAsc(com.velora.backend.entity.quotation.ApprovalStatus status);

    /** Quotations for a whole page of bookings in one query. */
    List<Quotation> findByBookingIdIn(Collection<Long> bookingIds);

    /** How many of a customer's bookings in {@code bookingStatuses} have a quotation in {@code status}. */
    @Query("""
            select count(q) from Quotation q
            where q.booking.customer.id = :customerId
              and q.status = :status
              and q.booking.status in :bookingStatuses
            """)
    long countForCustomer(@Param("customerId") Long customerId,
                          @Param("status") QuotationStatus status,
                          @Param("bookingStatuses") Collection<BookingStatus> bookingStatuses);

    /** Across every customer: how many bookings in {@code bookingStatuses} have a quotation in {@code status}. */
    long countByStatusAndBooking_StatusIn(QuotationStatus status, Collection<BookingStatus> bookingStatuses);

    /** Money each customer has actually committed: accepted quotations on bookings that were not cancelled. */
    @Query("""
            select q.booking.customer.id as customerId, sum(q.totalAmount) as total
            from Quotation q
            where q.booking.customer.id in :customerIds
              and q.status = :accepted
              and q.booking.status <> :cancelled
            group by q.booking.customer.id
            """)
    List<CustomerSpend> spendForCustomers(@Param("customerIds") Collection<Long> customerIds,
                                          @Param("accepted") QuotationStatus accepted,
                                          @Param("cancelled") BookingStatus cancelled);

    interface CustomerSpend {
        Long getCustomerId();

        BigDecimal getTotal();
    }

    /**
     * Every quotation with the people and category it needs for the admin list, in one query: the inverse
     * one-to-one on User is always loaded eagerly, so without the profile paths each customer and professional
     * would cost an extra round trip.
     */
    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.customer.professionalProfile",
            "booking.professional", "booking.professional.professionalProfile", "booking.category"})
    List<Quotation> findAllByOrderByIdDesc();

    Page<Quotation> findByBooking_CustomerId(Long customerId, Pageable pageable);

    Page<Quotation> findByBooking_CustomerIdAndStatusNot(Long customerId, QuotationStatus status, Pageable pageable);

    Page<Quotation> findByBooking_ProfessionalId(Long professionalId, Pageable pageable);
}
