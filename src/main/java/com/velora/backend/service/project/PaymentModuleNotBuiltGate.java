package com.velora.backend.service.project;

import com.velora.backend.entity.project.Project;
import org.springframework.stereotype.Component;

/** No payments exist yet, so no project can have a verified initial payment. Acceptance of a quotation is not a payment. */
@Component
public class PaymentModuleNotBuiltGate implements AdvancePaymentGate {
    @Override
    public boolean isSatisfied(Project project) {
        return false;
    }
}
