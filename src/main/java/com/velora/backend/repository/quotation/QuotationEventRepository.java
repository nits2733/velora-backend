package com.velora.backend.repository.quotation;

import com.velora.backend.entity.quotation.QuotationEvent;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuotationEventRepository extends JpaRepository<QuotationEvent, Long> {

    @EntityGraph(attributePaths = {"actor"})
    List<QuotationEvent> findByQuotationIdOrderByCreatedAtAscIdAsc(Long quotationId);
}
