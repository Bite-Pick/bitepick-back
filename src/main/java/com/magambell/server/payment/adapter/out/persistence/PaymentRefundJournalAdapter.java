package com.magambell.server.payment.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.order.domain.enums.RejectReason;
import com.magambell.server.payment.app.port.out.PaymentRefundJournalPort;
import com.magambell.server.payment.app.port.out.response.PaymentRefundDTO;
import com.magambell.server.payment.domain.entity.PaymentRefund;
import com.magambell.server.payment.domain.repository.PaymentRefundRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Adapter
@RequiredArgsConstructor
@Transactional(propagation = Propagation.REQUIRES_NEW)
public class PaymentRefundJournalAdapter implements PaymentRefundJournalPort {
    private final PaymentRefundRepository repository;

    @Override
    public Optional<PaymentRefundDTO> find(String merchantUid) {
        return repository.findById(merchantUid).map(PaymentRefundDTO::from);
    }

    @Override
    public PaymentRefundDTO begin(String merchantUid, int amount, String reason, RejectReason rejectReason) {
        PaymentRefund refund = repository.findById(merchantUid)
                .orElseGet(() -> repository.save(PaymentRefund.request(merchantUid, amount, reason, rejectReason)));
        refund.validateAmount(amount);
        return PaymentRefundDTO.from(refund);
    }

    @Override
    public PaymentRefundDTO confirm(String merchantUid, int refundedAmount) {
        PaymentRefund refund = repository.findById(merchantUid).orElseThrow();
        refund.confirm(refundedAmount);
        return PaymentRefundDTO.from(refund);
    }

    @Override
    public void reopenForLatePayment(String merchantUid) {
        repository.findById(merchantUid).orElseThrow().reopenForLatePayment();
    }

    @Override
    public void markUnknown(String merchantUid, String failureType) {
        repository.findById(merchantUid).orElseThrow().markUnknown(failureType);
    }
}
