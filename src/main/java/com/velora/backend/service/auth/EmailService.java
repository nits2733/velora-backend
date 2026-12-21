package com.velora.backend.service.auth;

import com.velora.backend.entity.auth.OtpPurpose;

public interface EmailService {
    void sendOtpEmail(String toEmail, String otp, OtpPurpose purpose);

    /** A plain-text notification (payments etc.). Default does nothing so existing implementations keep working. */
    default void sendNotificationEmail(String toEmail, String subject, String plainText) {
    }
}
