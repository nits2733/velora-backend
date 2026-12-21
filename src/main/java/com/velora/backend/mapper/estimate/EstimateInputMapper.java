package com.velora.backend.mapper.estimate;

import com.velora.backend.dto.estimate.EstimateInputResponse;
import com.velora.backend.entity.estimate.EstimateInput;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class EstimateInputMapper {

    public EstimateInputResponse toResponse(EstimateInput i) {
        BigDecimal total = i.getItems().stream().map(x -> x.getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new EstimateInputResponse(i.getId(), i.getBooking().getId(),
                i.getSiteVisit() == null ? null : i.getSiteVisit().getId(),
                i.getSubmittedBy().getId(), i.getSubmittedBy().getFullName(), i.getTechnicalNotes(),
                i.getItems().stream().map(x -> new EstimateInputResponse.Item(x.getId(), x.getKind(), x.getDescription(),
                        x.getQuantity(), x.getUnit(), x.getUnitCost(), x.getAmount())).toList(),
                i.getMedia().stream().map(m -> new EstimateInputResponse.Media(m.getId(), m.getUrl(), m.getCaption(),
                        m.getCreatedAt())).toList(),
                total, i.getCreatedAt(), i.getUpdatedAt());
    }
}
