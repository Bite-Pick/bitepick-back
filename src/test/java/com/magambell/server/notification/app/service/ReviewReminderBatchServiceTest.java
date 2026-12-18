package com.magambell.server.notification.app.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.order.app.port.out.OrderQueryPort;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReviewReminderBatchServiceTest {

    private static final LocalDateTime RUN_AT = LocalDateTime.of(2026, 12, 19, 15, 21, 35, 123456789);
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 19, 14, 20);
    private static final LocalDateTime END = START.plusMinutes(1);

    @Mock private OrderQueryPort orderQueryPort;
    @Mock private NotificationUseCase notificationUseCase;
    @InjectMocks private ReviewReminderBatchService service;

    @Test
    @DisplayName("실행 시각의 초를 버리고 직전 1분에 완료 후 1시간이 된 주문을 조회한다")
    void processesPreviousMinuteWithFixedWindow() {
        when(orderQueryPort.findReviewReminderOrderIdsAfter(START, END, null, 100)).thenReturn(List.of(1L, 2L));

        service.notifyReviewReminders(RUN_AT);

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END, null, 100);
        verify(notificationUseCase).notifyReviewReminder(1L, START, END);
        verify(notificationUseCase).notifyReviewReminder(2L, START, END);
        verifyNoMoreInteractions(orderQueryPort, notificationUseCase);
    }

    @Test
    @DisplayName("대상이 없으면 주문별 알림을 호출하지 않는다")
    void doesNothingWithoutCandidates() {
        service.notifyReviewReminders(RUN_AT);

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END, null, 100);
        verifyNoInteractions(notificationUseCase);
    }

    @Test
    @DisplayName("자정을 넘어도 이전 날짜의 정확한 1분 구간을 조회한다")
    void handlesDateBoundary() {
        service.notifyReviewReminders(LocalDateTime.of(2026, 12, 20, 0, 0));

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(
                LocalDateTime.of(2026, 12, 19, 22, 59),
                LocalDateTime.of(2026, 12, 19, 23, 0), null, 100);
    }

    @Test
    @DisplayName("100건을 넘으면 마지막 ID 다음부터 조회하여 같은 구간의 나머지 주문도 처리한다")
    void processesMultipleBatches() {
        List<Long> firstBatch = LongStream.rangeClosed(1, 100).boxed().toList();
        when(orderQueryPort.findReviewReminderOrderIdsAfter(START, END, null, 100)).thenReturn(firstBatch);
        when(orderQueryPort.findReviewReminderOrderIdsAfter(START, END, 100L, 100)).thenReturn(List.of(101L));

        service.notifyReviewReminders(RUN_AT);

        for (long id = 1; id <= 101; id++) {
            verify(notificationUseCase).notifyReviewReminder(id, START, END);
        }
        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END, null, 100);
        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END, 100L, 100);
        verifyNoMoreInteractions(orderQueryPort, notificationUseCase);
    }

    @Test
    @DisplayName("정확히 100건이면 다음 조회가 빈 결과일 때 종료한다")
    void stopsAtEmptyNextBatch() {
        when(orderQueryPort.findReviewReminderOrderIdsAfter(START, END, null, 100))
                .thenReturn(LongStream.rangeClosed(1, 100).boxed().toList());

        service.notifyReviewReminders(RUN_AT);

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END, 100L, 100);
    }

    @Test
    @DisplayName("주문 하나가 실패해도 재시도 없이 같은 묶음과 다음 묶음의 처리를 계속한다")
    void continuesAfterOrderFailureWithoutRetry() {
        when(orderQueryPort.findReviewReminderOrderIdsAfter(START, END, null, 100))
                .thenReturn(LongStream.rangeClosed(1, 100).boxed().toList());
        when(orderQueryPort.findReviewReminderOrderIdsAfter(START, END, 100L, 100)).thenReturn(List.of(101L));
        doThrow(new IllegalStateException("DB error"))
                .when(notificationUseCase).notifyReviewReminder(1L, START, END);

        service.notifyReviewReminders(RUN_AT);

        for (long id = 1; id <= 101; id++) {
            verify(notificationUseCase).notifyReviewReminder(id, START, END);
        }
        verifyNoMoreInteractions(notificationUseCase);
    }

    @Test
    @DisplayName("서버가 실행을 놓친 뒤 호출되어도 현재 구간만 조회하고 중간 구간은 보충하지 않는다")
    void doesNotCatchUpMissedRuns() {
        service.notifyReviewReminders(RUN_AT);
        service.notifyReviewReminders(RUN_AT.plusHours(2));

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END, null, 100);
        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START.plusHours(2), END.plusHours(2), null, 100);
        verifyNoMoreInteractions(orderQueryPort);
    }

    @Test
    @DisplayName("조회 실패는 같은 실행에서 반복하지 않고 종료한다")
    void doesNotRetryQueryFailure() {
        when(orderQueryPort.findReviewReminderOrderIdsAfter(any(), any(), any(), anyInt()))
                .thenThrow(new IllegalStateException("DB unavailable"));

        assertThatThrownBy(() -> service.notifyReviewReminders(RUN_AT)).isInstanceOf(IllegalStateException.class);

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END, null, 100);
        verifyNoMoreInteractions(orderQueryPort);
        verifyNoInteractions(notificationUseCase);
    }
}
