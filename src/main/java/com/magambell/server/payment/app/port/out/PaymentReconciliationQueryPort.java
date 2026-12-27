package com.magambell.server.payment.app.port.out;

import com.magambell.server.payment.app.port.out.response.PaymentReconciliationTargetDTO;
import java.time.LocalDateTime;
import java.util.List;

public interface PaymentReconciliationQueryPort {
    List<PaymentReconciliationTargetDTO> findTargets(LocalDateTime pendingBefore, LocalDateTime retryBefore,
                                                    LocalDateTime latePaymentAfter,
                                                    Long afterPaymentId, int limit);
}
