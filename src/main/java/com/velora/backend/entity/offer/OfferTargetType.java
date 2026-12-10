package com.velora.backend.entity.offer;

/** Where tapping the banner goes in the customer app. SERVICE and CATEGORY carry a category id in {@code targetValue}. */
public enum OfferTargetType {
    SERVICES,
    SERVICE,
    CATEGORY,
    EXPLORE,
    NONE;

    public boolean needsValue() {
        return this == SERVICE || this == CATEGORY;
    }
}
