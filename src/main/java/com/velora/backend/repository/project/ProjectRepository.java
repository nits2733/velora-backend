package com.velora.backend.repository.project;

import com.velora.backend.entity.project.Project;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, Long>, JpaSpecificationExecutor<Project> {

    @Override
    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.category", "quotation", "createdBy"})
    Optional<Project> findById(Long id);

    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.category", "quotation", "createdBy"})
    Optional<Project> findByQuotationId(Long quotationId);

    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.category", "quotation", "createdBy"})
    Optional<Project> findByBookingId(Long bookingId);

    boolean existsByQuotationId(Long quotationId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<Project> findWithLockById(Long id);

    List<Project> findByQuotationIdIn(Collection<Long> quotationIds);
}
