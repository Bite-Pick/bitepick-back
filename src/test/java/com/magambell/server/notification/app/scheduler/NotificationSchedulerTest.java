package com.magambell.server.notification.app.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.notification.app.port.in.ReviewReminderBatchUseCase;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

class NotificationSchedulerTest {

    @DisplayName("사장님 리뷰 묶음 알림은 매일 오전 10시 KST에 실행된다")
    @Test
    void notificationDailyOwnerReviewSummarySchedule() throws NoSuchMethodException {
        Method method = NotificationScheduler.class
                .getDeclaredMethod("notificationDailyOwnerReviewSummary");
        Scheduled scheduled = method.getAnnotation(Scheduled.class);

        assertThat(scheduled).isNotNull();
        assertThat(scheduled.cron()).isEqualTo("0 0 10 * * *");
        assertThat(scheduled.zone()).isEqualTo("Asia/Seoul");
    }

    @DisplayName("사장님 리뷰 묶음 알림 스케줄러는 알림 유스케이스를 호출한다")
    @Test
    void notificationDailyOwnerReviewSummary() {
        NotificationUseCase notificationUseCase = mock(NotificationUseCase.class);
        NotificationScheduler notificationScheduler = new NotificationScheduler(notificationUseCase,
                mock(ReviewReminderBatchUseCase.class));

        notificationScheduler.notificationDailyOwnerReviewSummary();

        verify(notificationUseCase).notifyDailyOwnerReviewSummary();
    }

    @DisplayName("리뷰 리마인드는 매분 정각에 실행된다")
    @Test
    void reviewReminderSchedule() throws NoSuchMethodException {
        Scheduled scheduled = NotificationScheduler.class.getDeclaredMethod("notificationReviewReminder")
                .getAnnotation(Scheduled.class);

        assertThat(scheduled).isNotNull();
        assertThat(scheduled.cron()).isEqualTo("0 * * * * *");
        assertThat(scheduled.zone()).isEqualTo("UTC");
    }

    @DisplayName("리뷰 리마인드 스케줄러는 UTC 실행 시각을 배치 유스케이스에 전달한다")
    @Test
    void callsReviewReminderBatchWithUtcTime() {
        ReviewReminderBatchUseCase batchUseCase = mock(ReviewReminderBatchUseCase.class);
        NotificationScheduler scheduler = new NotificationScheduler(mock(NotificationUseCase.class), batchUseCase);
        LocalDateTime before = LocalDateTime.now(ZoneOffset.UTC);

        scheduler.notificationReviewReminder();

        LocalDateTime after = LocalDateTime.now(ZoneOffset.UTC);
        ArgumentCaptor<LocalDateTime> runAt = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(batchUseCase).notifyReviewReminders(runAt.capture());
        assertThat(runAt.getValue()).isBetween(before, after);
    }
}
