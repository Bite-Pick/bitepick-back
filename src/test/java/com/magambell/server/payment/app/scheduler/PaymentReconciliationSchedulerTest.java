package com.magambell.server.payment.app.scheduler;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.magambell.server.payment.app.port.in.PaymentReconciliationUseCase;
import com.magambell.server.payment.app.port.out.PaymentReconciliationQueryPort;
import com.magambell.server.payment.app.port.out.response.PaymentReconciliationTargetDTO;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PaymentReconciliationSchedulerTest {
    private final PaymentReconciliationQueryPort query = mock(PaymentReconciliationQueryPort.class);
    private final PaymentReconciliationUseCase reconciliation = mock(PaymentReconciliationUseCase.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T03:40:00Z"), ZoneOffset.UTC);
    private final PaymentReconciliationScheduler scheduler =
            new PaymentReconciliationScheduler(query, reconciliation, clock, 30, 5, 120, 2);

    @Test
    @DisplayName("한 건이 실패해도 나머지를 처리하고 고정된 기준 시각과 다음 ID로 조회한다")
    void continuesAfterItemFailure() {
        var pendingBefore = LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault()).minusMinutes(30);
        var retryBefore = LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault()).minusMinutes(5);
        var latePaymentAfter = LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault()).minusMinutes(120);
        when(query.findTargets(pendingBefore, retryBefore, latePaymentAfter, null, 2)).thenReturn(List.of(
                new PaymentReconciliationTargetDTO(1L, "first"), new PaymentReconciliationTargetDTO(2L, "second")));
        when(query.findTargets(pendingBefore, retryBefore, latePaymentAfter, 2L, 2)).thenReturn(List.of());
        doThrow(new IllegalStateException("조회 실패")).when(reconciliation).reconcile("first", pendingBefore);
        scheduler.reconcilePayments();
        verify(reconciliation).reconcile("first", pendingBefore);
        verify(reconciliation).reconcile("second", pendingBefore);
        verify(query).findTargets(pendingBefore, retryBefore, latePaymentAfter, 2L, 2);
    }

    @Test
    @DisplayName("대상 조회 자체가 실패해도 실행 잠금을 풀어 다음 실행을 허용한다")
    void resetsRunningAfterQueryFailure() {
        when(query.findTargets(any(), any(), any(), isNull(), eq(2)))
                .thenThrow(new IllegalStateException("DB 조회 실패")).thenReturn(List.of());
        assertThatThrownBy(scheduler::reconcilePayments).isInstanceOf(IllegalStateException.class);
        scheduler.reconcilePayments();
        verify(query, times(2)).findTargets(any(), any(), any(), isNull(), eq(2));
    }

    @Test
    @DisplayName("같은 인스턴스에서 실행 중인 배치를 중복 시작하지 않는다")
    void skipsOverlappingRun() {
        doAnswer(invocation -> {
            scheduler.reconcilePayments();
            return List.of();
        }).when(query).findTargets(any(), any(), any(), isNull(), eq(2));
        scheduler.reconcilePayments();
        verify(query, times(1)).findTargets(any(), any(), any(), isNull(), eq(2));
    }
}
