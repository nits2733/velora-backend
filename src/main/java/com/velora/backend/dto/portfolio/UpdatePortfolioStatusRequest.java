package com.velora.backend.dto.portfolio;

import com.velora.backend.entity.portfolio.PortfolioStatus;
import jakarta.validation.constraints.NotNull;

/** ACTIVE publishes the item to the customer app; DRAFT unpublishes it. */
public record UpdatePortfolioStatusRequest(@NotNull PortfolioStatus status) {
}
