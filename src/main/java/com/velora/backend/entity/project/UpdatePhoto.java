package com.velora.backend.entity.project;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One photograph Admin chose to show a customer in a progress update. Stored as a plain image URL, no media row. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdatePhoto {
    @Column(nullable = false, length = 1000)
    private String url;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MediaPhase phase;
}
