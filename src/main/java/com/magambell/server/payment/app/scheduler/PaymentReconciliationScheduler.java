package com.magambell.server.payment.app.scheduler;

import com.magambell.server.payment.app.port.in.PaymentReconciliationUseCase;
import com.magambell.server.payment.app.port.out.PaymentReconciliationQueryPort;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "payment.reconciliation", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PaymentReconciliationScheduler {
    private final PaymentReconciliationQueryPort queryPort;
    private final PaymentReconciliationUseCase reconciliationUseCase;
    private final Clock clock;
    private final int pendingMinutes;
    private final int retryMinutes;
    private final int latePaymentMinutes;
    private final int batchSize;
    private final AtomicBoolean running = new AtomicBoolean();

    public PaymentReconciliationScheduler(PaymentReconciliationQueryPort queryPort,
                                           PaymentReconciliationUseCase reconciliationUseCase,
                                           @Qualifier("couponClock") Clock clock,
                                           @Value("${payment.reconciliation.pending-minutes:30}") int pendingMinutes,
                                           @Value("${payment.reconciliation.retry-minutes:5}") int retryMinutes,
                                           @Value("${payment.reconciliation.late-payment-minutes:120}") int latePaymentMinutes,
                                           @Value("${payment.reconciliation.batch-size:100}") int batchSize) {
        if (pendingMinutes < 1 || retryMinutes < 1 || latePaymentMinutes <= pendingMinutes || batchSize < 1 || batchSize > 500) {
            throw new IllegalArgumentException("결제 재확인 대기 시간과 배치 크기 설정이 올바르지 않습니다.");
        }
        this.queryPort = queryPort;
        this.reconciliationUseCase = reconciliationUseCase;
        this.clock = clock;
        this.pendingMinutes = pendingMinutes;
        this.retryMinutes = retryMinutes;
        this.latePaymentMinutes = latePaymentMinutes;
        this.batchSize = batchSize;
    }

    @Scheduled(cron = "${payment.reconciliation.cron:0 */5 * * * *}")
    public void reconcilePayments() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        long checked = 0;
        long failed = 0;
        try {
            // createdAt/modifiedAt은 기존 JPA Auditing과 동일한 서버 기본 시간대로 비교한다.
            var auditNow = LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault());
            var pendingBefore = auditNow.minusMinutes(pendingMinutes);
            var retryBefore = auditNow.minusMinutes(retryMinutes);
            var latePaymentAfter = auditNow.minusMinutes(latePaymentMinutes);
            Long afterPaymentId = null;
            while (true) {
                var targets = queryPort.findTargets(pendingBefore, retryBefore, latePaymentAfter,
                        afterPaymentId, batchSize);
                if (targets.isEmpty()) {
                    break;
                }
                for (var target : targets) {
                    try {
                        reconciliationUseCase.reconcile(target.merchantUid(), pendingBefore);
                    } catch (RuntimeException e) {
                        failed++;
                        log.warn("결제 재확인 미확정 - 다음 실행에서 재시도: merchantUid={}", target.merchantUid(), e);
                    }
                    checked++;
                }
                // 실패·진행 중인 앞쪽 결제가 남아도 다음 ID로 이동한다.
                afterPaymentId = targets.getLast().paymentId();
            }
            log.info("결제 재확인 배치 완료: checked={}, failed={}", checked, failed);
        } finally {
            running.set(false);
        }
    }
}
