package com.velora.backend.dto.notification;

import com.velora.backend.entity.notification.NotificationType;

import java.util.List;

/** {@code types} empty = any type. {@code urgent} true = only notifications about urgent bookings. */
public record NotificationFilter(List<NotificationType> types, boolean unreadOnly, boolean urgent) {

    public static NotificationFilter none() {
        return new NotificationFilter(List.of(), false, false);
    }
}
