package com.magambell.server.payment.domain.repository;

import com.magambell.server.payment.domain.entity.PaymentRefund;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRefundRepository extends JpaRepository<PaymentRefund, String> {
}
