package com.magambell.server.coupon.app.service;

import com.magambell.server.coupon.app.port.in.CouponPaymentUseCase;
import com.magambell.server.coupon.app.port.out.CouponReservationQueryPort;
import com.magambell.server.coupon.app.port.out.MemberCouponCommandPort;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import java.util.Objects;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class CouponPaymentService implements CouponPaymentUseCase {
    private final CouponReservationQueryPort couponQueryPort;
    private final MemberCouponCommandPort couponCommandPort;
    private final Clock clock;

    public CouponPaymentService(CouponReservationQueryPort couponQueryPort, MemberCouponCommandPort couponCommandPort,
                                 @Qualifier("couponClock") Clock clock) {
        this.couponQueryPort = couponQueryPort;
        this.couponCommandPort = couponCommandPort;
        this.clock = clock;
    }

    @Override
    public boolean canConfirmPayment(Order order) {
        if (order.getMemberCoupon() == null) {
            return true;
        }
        var coupon = couponQueryPort.findOwnedCouponForUpdate(order.getUser().getId(), order.getMemberCoupon().getId());
        return coupon.getStatus() == MemberCouponStatus.RESERVED
                && Objects.equals(coupon.getReservedOrderId(), order.getId());
    }

    @Override
    public void confirmPayment(Order order) {
        if (order.getMemberCoupon() == null) {
            return;
        }
        var coupon = couponQueryPort.findOwnedCouponForUpdate(order.getUser().getId(), order.getMemberCoupon().getId());
        if (coupon.confirmPayment(order.getId(), LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC))) {
            couponCommandPort.flushChanges();
        }
    }

    @Override
    public void releaseFailedPayment(Order order) {
        if (order.getMemberCoupon() == null) {
            return;
        }
        var coupon = couponQueryPort.findOwnedCouponForUpdate(order.getUser().getId(), order.getMemberCoupon().getId());
        if (coupon.releaseFailedPayment(order.getId(), LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC))) {
            couponCommandPort.flushChanges();
        }
    }
}
