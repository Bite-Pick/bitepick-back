package com.magambell.server.notification.app.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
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
    @DisplayName("실행이 지연되면 이전 시도 구간의 끝부터 현재 종료 시각까지 이어서 처리한다")
    void catchesUpDelayedRuns() {
        service.notifyReviewReminders(RUN_AT);
        when(orderQueryPort.findReviewReminderOrderIdsAfter(END, END.plusMinutes(2), null, 100))
                .thenReturn(List.of(3L));

        service.notifyReviewReminders(RUN_AT.plusMinutes(2));

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END, null, 100);
        verify(orderQueryPort).findReviewReminderOrderIdsAfter(END, END.plusMinutes(2), null, 100);
        verify(notificationUseCase).notifyReviewReminder(3L, END, END.plusMinutes(2));
        verifyNoMoreInteractions(orderQueryPort);
    }

    @Test
    @DisplayName("재시작한 새 인스턴스는 이전 기록 없이 현재 직전 1분만 처리한다")
    void resetsWindowAfterRestart() {
        service.notifyReviewReminders(RUN_AT);
        ReviewReminderBatchService restarted = new ReviewReminderBatchService(orderQueryPort, notificationUseCase);

        restarted.notifyReviewReminders(RUN_AT.plusHours(2));

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END, null, 100);
        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START.plusHours(2), END.plusHours(2), null, 100);
        verifyNoMoreInteractions(orderQueryPort);
    }

    @Test
    @DisplayName("같은 분의 재호출이나 과거 시각의 호출은 구간을 되돌리거나 재시도하지 않는다")
    void ignoresDuplicateOrEarlierRuns() {
        service.notifyReviewReminders(RUN_AT);
        service.notifyReviewReminders(RUN_AT.plusSeconds(1));
        service.notifyReviewReminders(RUN_AT.minusMinutes(1));
        service.notifyReviewReminders(RUN_AT.plusMinutes(1));

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END, null, 100);
        verify(orderQueryPort).findReviewReminderOrderIdsAfter(END, END.plusMinutes(1), null, 100);
        verifyNoMoreInteractions(orderQueryPort);
    }

    @Test
    @DisplayName("첫 조회가 실패해도 최초 시작점을 유지하고 조회 완료 후에만 구간을 이동한다")
    void preservesInitialStartWhenFirstQueryFails() {
        when(orderQueryPort.findReviewReminderOrderIdsAfter(START, END, null, 100))
                .thenThrow(new IllegalStateException("DB unavailable"));

        assertThatThrownBy(() -> service.notifyReviewReminders(RUN_AT)).isInstanceOf(IllegalStateException.class);
        service.notifyReviewReminders(RUN_AT.plusMinutes(2));

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END, null, 100);
        service.notifyReviewReminders(RUN_AT.plusMinutes(3));

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END.plusMinutes(2), null, 100);
        verify(orderQueryPort).findReviewReminderOrderIdsAfter(END.plusMinutes(2), END.plusMinutes(3), null, 100);
        verifyNoMoreInteractions(orderQueryPort);
    }

    @Test
    @DisplayName("중간 페이지 조회 실패 후에는 이전 ID 커서를 버리고 같은 시작 구간을 재조회한다")
    void reReadsWindowAfterPageFailure() {
        List<Long> firstBatch = LongStream.rangeClosed(1, 100).boxed().toList();
        when(orderQueryPort.findReviewReminderOrderIdsAfter(START, END, null, 100)).thenReturn(firstBatch);
        when(orderQueryPort.findReviewReminderOrderIdsAfter(START, END, 100L, 100))
                .thenThrow(new IllegalStateException("Second page unavailable"));

        assertThatThrownBy(() -> service.notifyReviewReminders(RUN_AT)).isInstanceOf(IllegalStateException.class);
        // 재조회에서는 이미 PROCESSED인 1~100번 주문이 제외된 결과를 반환한다.
        when(orderQueryPort.findReviewReminderOrderIdsAfter(START, END.plusMinutes(1), null, 100))
                .thenReturn(List.of(101L));
        service.notifyReviewReminders(RUN_AT.plusMinutes(1));

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END.plusMinutes(1), null, 100);
        for (long id = 1; id <= 100; id++) {
            verify(notificationUseCase).notifyReviewReminder(id, START, END);
        }
        verify(notificationUseCase).notifyReviewReminder(101L, START, END.plusMinutes(1));
        verifyNoMoreInteractions(notificationUseCase);
    }

    @Test
    @DisplayName("정상 실행 이후 조회가 실패해도 마지막으로 조회 완료한 구간 끝을 유지한다")
    void preservesCompletedWindowAfterLaterQueryFailure() {
        service.notifyReviewReminders(RUN_AT);
        when(orderQueryPort.findReviewReminderOrderIdsAfter(END, END.plusMinutes(1), null, 100))
                .thenThrow(new IllegalStateException("DB unavailable"));

        assertThatThrownBy(() -> service.notifyReviewReminders(RUN_AT.plusMinutes(1)))
                .isInstanceOf(IllegalStateException.class);
        service.notifyReviewReminders(RUN_AT.plusMinutes(3));

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(END, END.plusMinutes(3), null, 100);
    }

    @Test
    @DisplayName("첫 실행이 연속 실패해도 시작점을 유지하며 같은 분에도 재조회할 수 있다")
    void preservesStartAcrossRepeatedFailures() {
        when(orderQueryPort.findReviewReminderOrderIdsAfter(START, END, null, 100))
                .thenThrow(new IllegalStateException("DB unavailable"));

        assertThatThrownBy(() -> service.notifyReviewReminders(RUN_AT)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.notifyReviewReminders(RUN_AT)).isInstanceOf(IllegalStateException.class);
        service.notifyReviewReminders(RUN_AT.plusMinutes(2));

        verify(orderQueryPort, times(2)).findReviewReminderOrderIdsAfter(START, END, null, 100);
        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START, END.plusMinutes(2), null, 100);
    }

    @Test
    @DisplayName("조회 실패한 구간이 있어도 재시작하면 기록을 초기화하고 직전 1분만 조회한다")
    void dropsFailedWindowAfterRestart() {
        when(orderQueryPort.findReviewReminderOrderIdsAfter(START, END, null, 100))
                .thenThrow(new IllegalStateException("DB unavailable"));
        assertThatThrownBy(() -> service.notifyReviewReminders(RUN_AT)).isInstanceOf(IllegalStateException.class);

        ReviewReminderBatchService restarted = new ReviewReminderBatchService(orderQueryPort, notificationUseCase);
        restarted.notifyReviewReminders(RUN_AT.plusHours(2));

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(START.plusHours(2), END.plusHours(2), null, 100);
        verifyNoInteractions(notificationUseCase);
    }

    @Test
    @DisplayName("자정을 넘겨 지연되어도 이전 구간 끝부터 연속 조회한다")
    void catchesUpAcrossMidnight() {
        LocalDateTime beforeMidnight = LocalDateTime.of(2026, 12, 19, 23, 59);
        service.notifyReviewReminders(beforeMidnight);
        service.notifyReviewReminders(beforeMidnight.plusMinutes(3));

        verify(orderQueryPort).findReviewReminderOrderIdsAfter(
                LocalDateTime.of(2026, 12, 19, 22, 58),
                LocalDateTime.of(2026, 12, 19, 22, 59), null, 100);
        verify(orderQueryPort).findReviewReminderOrderIdsAfter(
                LocalDateTime.of(2026, 12, 19, 22, 59),
                LocalDateTime.of(2026, 12, 19, 23, 2), null, 100);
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
