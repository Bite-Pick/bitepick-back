package com.magambell.server.payment.app.port.in;

import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.payment.infra.PortOnePaymentResponse;

public interface PaymentResultUseCase {
    /** 결제 잠금을 보유한 트랜잭션에서 결제사 재조회 결과를 반영한다. */
    void applyVerifiedResult(Payment payment, PortOnePaymentResponse response);

    /** 결제 잠금을 보유한 트랜잭션에서, 결제사에서 미결제가 확인된 대기 주문을 종료하고 쿠폰 예약을 해제한다. */
    void closeUnpaid(Payment payment);
}
