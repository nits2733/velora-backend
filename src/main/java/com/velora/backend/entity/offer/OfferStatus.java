package com.velora.backend.entity.offer;

/** Computed, never stored. OFF wins over everything: an admin switched it off. */
public enum OfferStatus {
    LIVE,
    SCHEDULED,
    EXPIRED,
    OFF
}
