package com.velora.backend.repository.estimate;

import com.velora.backend.entity.estimate.EstimateInput;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EstimateInputRepository extends JpaRepository<EstimateInput, Long> {

    @EntityGraph(attributePaths = {"submittedBy"})
    List<EstimateInput> findByBookingIdOrderByCreatedAtAsc(Long bookingId);

    @EntityGraph(attributePaths = {"submittedBy", "booking"})
    Optional<EstimateInput> findWithDetailsById(Long id);
}
