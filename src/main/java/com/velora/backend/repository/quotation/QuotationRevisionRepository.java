package com.velora.backend.repository.quotation;

import com.velora.backend.entity.quotation.QuotationRevision;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface QuotationRevisionRepository extends JpaRepository<QuotationRevision, Long> {

    @EntityGraph(attributePaths = {"createdBy"})
    List<QuotationRevision> findByQuotationIdOrderByRevisionNumberAsc(Long quotationId);

    @EntityGraph(attributePaths = {"createdBy"})
    Optional<QuotationRevision> findByQuotationIdAndRevisionNumber(Long quotationId, int revisionNumber);
}
