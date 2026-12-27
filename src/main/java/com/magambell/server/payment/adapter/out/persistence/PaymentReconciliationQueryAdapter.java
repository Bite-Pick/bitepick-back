package com.magambell.server.payment.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.payment.app.port.out.PaymentReconciliationQueryPort;
import com.magambell.server.payment.app.port.out.response.PaymentReconciliationTargetDTO;
import com.magambell.server.payment.domain.repository.PaymentRepository;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@Adapter
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentReconciliationQueryAdapter implements PaymentReconciliationQueryPort {
    private final PaymentRepository paymentRepository;

    @Override
    public List<PaymentReconciliationTargetDTO> findTargets(LocalDateTime pendingBefore, LocalDateTime retryBefore,
                                                           LocalDateTime latePaymentAfter,
                                                           Long afterPaymentId, int limit) {
        if (pendingBefore == null || retryBefore == null || latePaymentAfter == null || limit < 1 || limit > 500) {
            throw new IllegalArgumentException("결제 재확인 조회 조건이 올바르지 않습니다.");
        }
        return paymentRepository.findReconciliationTargets(pendingBefore, retryBefore, latePaymentAfter, afterPaymentId, limit);
    }
}
