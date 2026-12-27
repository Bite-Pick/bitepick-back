package com.magambell.server.coupon.app.service;

import com.magambell.server.coupon.app.port.in.CouponCancellationUseCase;
import com.magambell.server.coupon.app.port.out.CouponReservationQueryPort;
import com.magambell.server.coupon.app.port.out.MemberCouponCommandPort;
import com.magambell.server.order.domain.entity.Order;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class CouponCancellationService implements CouponCancellationUseCase {
    private final CouponReservationQueryPort couponQueryPort;
    private final MemberCouponCommandPort couponCommandPort;
    private final Clock clock;

    public CouponCancellationService(CouponReservationQueryPort couponQueryPort,
                                      MemberCouponCommandPort couponCommandPort,
                                      @Qualifier("couponClock") Clock clock) {
        this.couponQueryPort = couponQueryPort;
        this.couponCommandPort = couponCommandPort;
        this.clock = clock;
    }

    @Override
    public void restoreAfterCancellation(Order order) {
        if (order.getMemberCoupon() == null) {
            return;
        }
        var coupon = couponQueryPort.findOwnedCouponForUpdate(order.getUser().getId(), order.getMemberCoupon().getId());
        if (coupon.restoreAfterCancellation(order.getId(), LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC))) {
            couponCommandPort.flushChanges();
        }
    }
}
