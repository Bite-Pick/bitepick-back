package com.magambell.server.payment.app.port.in;

import java.time.LocalDateTime;

public interface PaymentReconciliationUseCase {
    void reconcile(String merchantUid, LocalDateTime pendingBefore);
}
