package com.velora.backend.dto.notification;

import com.velora.backend.entity.notification.DevicePlatform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegisterDeviceRequest(
        @NotBlank @Size(max = 300) String token,
        @NotNull DevicePlatform platform
) {
}
