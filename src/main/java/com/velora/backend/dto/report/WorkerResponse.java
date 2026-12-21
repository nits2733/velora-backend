package com.velora.backend.dto.report;

import com.velora.backend.entity.workforce.WorkerType;

public record WorkerResponse(Long id, String fullName, WorkerType workerType, String trade, boolean active) {
}
