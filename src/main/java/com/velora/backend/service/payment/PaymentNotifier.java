package com.velora.backend.service.payment;

import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.payment.Payment;
import com.velora.backend.entity.payment.PaymentRequest;
import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.User;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.auth.EmailService;
import com.velora.backend.service.notification.NotificationService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** In-app and push (via NotificationService) plus email for the customer. Email goes out only after the transaction commits and never fails it. No SMS or WhatsApp. */
@Component
@RequiredArgsConstructor
@Slf4j
class PaymentNotifier {

    private final NotificationService notificationService;
    private final EmailService emailService;
    private final UserRepository userRepository;

    void toCustomer(PaymentRequest r, NotificationType type, String title, String body) {
        User customer = r.getProject().getBooking().getCustomer();
        notificationService.create(customer, type, title, body, r.getProject().getBooking().getId());
        String email = customer.getEmail();
        if (email != null && !email.isBlank()) {
            afterCommit(() -> {
                try {
                    emailService.sendNotificationEmail(email, "Grihvasu: " + title, body + "\n\nProject " + r.getProject().getProjectCode());
                } catch (RuntimeException e) {
                    log.warn("Payment email to a customer failed: {}", e.getMessage());
                }
            });
        }
    }

    void toDirectors(Payment p) {
        List<User> staff = userRepository.findByRole(com.velora.backend.entity.user.Role.STAFF);
        for (User u : staff) {
            Hibernate.initialize(u.getPermissions());
            if (u.getAccountStatus() != AccountStatus.SUSPENDED && UserPrincipal.fromEntity(u).hasPermission(Permission.VERIFY_PAYMENTS)
                    && !u.getId().equals(p.getRecordedBy().getId())) {
                notificationService.create(u, NotificationType.PAYMENT_AWAITING_VERIFICATION, "Payment waiting for verification",
                        p.getProject().getProjectCode() + ": " + p.getAmount().toPlainString() + " recorded by " + p.getRecordedBy().getFullName(),
                        p.getProject().getBooking().getId());
            }
        }
    }

    void toRecorder(Payment p, String title, String body) {
        notificationService.create(p.getRecordedBy(), NotificationType.PAYMENT_DECIDED, title, body, p.getProject().getBooking().getId());
    }

    private static void afterCommit(Runnable r) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    r.run();
                }
            });
        } else {
            r.run();
        }
    }
}
