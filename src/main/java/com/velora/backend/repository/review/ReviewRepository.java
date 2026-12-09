package com.velora.backend.repository.review;

import com.velora.backend.entity.review.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    boolean existsByBookingId(Long bookingId);

    Optional<Review> findByBookingId(Long bookingId);

    /** How many reviews each of these customers has written, in one query. */
    @Query("select r.customer.id as customerId, count(r) as total from Review r where r.customer.id in :customerIds group by r.customer.id")
    List<CustomerReviewCount> reviewCountsForCustomers(@Param("customerIds") Collection<Long> customerIds);

    interface CustomerReviewCount {
        Long getCustomerId();

        long getTotal();
    }

    /** Which of these bookings already have a review, in one query. */
    @Query("select r.booking.id from Review r where r.booking.id in :bookingIds")
    List<Long> findReviewedBookingIds(@Param("bookingIds") Collection<Long> bookingIds);

    /** Every review, used to recompute the aggregate - never returned to a client. */
    List<Review> findByProfessionalId(Long professionalId);

    Page<Review> findByProfessionalId(Long professionalId, Pageable pageable);
}
