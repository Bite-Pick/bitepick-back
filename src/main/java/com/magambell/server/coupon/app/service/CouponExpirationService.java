package com.magambell.server.coupon.app.service;

import com.magambell.server.coupon.app.port.in.CouponExpirationUseCase;
import com.magambell.server.coupon.app.port.out.MemberCouponCommandPort;
import com.magambell.server.coupon.app.port.out.MemberCouponQueryPort;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CouponExpirationService implements CouponExpirationUseCase {

    private final MemberCouponQueryPort memberCouponQueryPort;
    private final MemberCouponCommandPort memberCouponCommandPort;
    private final Clock clock;

    public CouponExpirationService(MemberCouponQueryPort memberCouponQueryPort, MemberCouponCommandPort memberCouponCommandPort,
                                   @Qualifier("couponClock") Clock clock) {
        this.memberCouponQueryPort = memberCouponQueryPort;
        this.memberCouponCommandPort = memberCouponCommandPort;
        this.clock = clock;
    }

    @Override
    public int expireBatch(int batchSize) {
        if (batchSize < 1 || batchSize > 500) {
            throw new IllegalArgumentException("쿠폰 만료 배치 크기는 1~500이어야 합니다.");
        }
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        List<MemberCoupon> coupons = memberCouponQueryPort.findExpiredAvailableForUpdate(now, batchSize);
        coupons.forEach(coupon -> coupon.expireIfNecessary(now));
        if (!coupons.isEmpty()) {
            memberCouponCommandPort.flushChanges();
        }
        return coupons.size();
    }
}
