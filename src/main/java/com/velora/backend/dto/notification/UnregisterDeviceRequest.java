package com.velora.backend.dto.notification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UnregisterDeviceRequest(@NotBlank @Size(max = 300) String token) {
}
