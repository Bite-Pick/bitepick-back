package com.magambell.server.payment.app.port.out;

import com.magambell.server.order.domain.enums.RejectReason;
import com.magambell.server.payment.app.port.out.response.PaymentRefundDTO;
import java.util.Optional;

/** 호출자는 결제 행 잠금을 보유해야 한다. 각 쓰기는 외부 호출 전후에 독립적으로 커밋한다. */
public interface PaymentRefundJournalPort {
    Optional<PaymentRefundDTO> find(String merchantUid);

    PaymentRefundDTO begin(String merchantUid, int amount, String reason, RejectReason rejectReason);

    PaymentRefundDTO confirm(String merchantUid, int refundedAmount);

    void markUnknown(String merchantUid, String failureType);
}
