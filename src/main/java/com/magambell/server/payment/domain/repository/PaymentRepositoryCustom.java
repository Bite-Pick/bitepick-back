package com.magambell.server.payment.domain.repository;

import com.magambell.server.payment.app.port.out.response.StoreSalesSummaryDTO;
import com.magambell.server.payment.domain.entity.Payment;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.List;
import com.magambell.server.payment.app.port.out.response.PaymentReconciliationTargetDTO;

public interface PaymentRepositoryCustom {
    List<PaymentReconciliationTargetDTO> findReconciliationTargets(LocalDateTime pendingBefore, LocalDateTime retryBefore,
                                                                  LocalDateTime latePaymentAfter,
                                                                  Long afterPaymentId, int limit);

    Optional<Payment> findByMerchantUidWithLockAndRelations(String merchantUid);

    StoreSalesSummaryDTO getStoreSalesSummary(Long storeId, LocalDateTime monthStartAt,
                                              LocalDateTime calculatedAt);
}
