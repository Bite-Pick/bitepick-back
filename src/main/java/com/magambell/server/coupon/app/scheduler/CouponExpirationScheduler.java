package com.magambell.server.coupon.app.scheduler;

import com.magambell.server.coupon.app.port.in.CouponExpirationUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "coupon.expiration", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CouponExpirationScheduler {

    private static final int BATCH_SIZE = 200;
    private final CouponExpirationUseCase couponExpirationUseCase;

    // 배치마다 별도 서비스 트랜잭션으로 처리해 전체 쿠폰을 한 번에 잠그거나 메모리에 올리지 않는다.
    @Scheduled(cron = "${coupon.expiration.cron:0 5 0 * * *}", zone = "Asia/Seoul")
    public void expireCoupons() {
        long total = 0;
        int processed;
        do {
            processed = couponExpirationUseCase.expireBatch(BATCH_SIZE);
            total += processed;
        } while (processed == BATCH_SIZE);
        log.info("쿠폰 만료 배치 완료: processed={}", total);
    }
}
