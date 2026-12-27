package com.magambell.server.coupon.app.scheduler;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;

import com.magambell.server.coupon.app.port.in.CouponExpirationUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CouponExpirationSchedulerTest {

    @Mock
    private CouponExpirationUseCase couponExpirationUseCase;
    @InjectMocks
    private CouponExpirationScheduler scheduler;

    @Test
    @DisplayName("만료 대상이 배치 크기보다 많으면 다음 트랜잭션으로 계속 처리한다")
    void drainsMoreThanOneBatch() {
        when(couponExpirationUseCase.expireBatch(200)).thenReturn(200, 200, 1);
        scheduler.expireCoupons();
        verify(couponExpirationUseCase, times(3)).expireBatch(200);
    }

    @Test
    @DisplayName("만료 대상이 없으면 한 번만 확인한다")
    void stopsOnEmptyBatch() {
        when(couponExpirationUseCase.expireBatch(200)).thenReturn(0);
        scheduler.expireCoupons();
        verify(couponExpirationUseCase).expireBatch(200);
    }
}
