package com.velora.backend.dto.moodboard;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ReplaceMoodboardRequest(@NotNull @Size(max = 200) List<String> items) {
}
