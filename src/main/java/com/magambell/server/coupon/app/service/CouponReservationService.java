package com.magambell.server.coupon.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.common.exception.UnauthorizedException;
import com.magambell.server.coupon.app.port.in.CouponReservationUseCase;
import com.magambell.server.coupon.app.port.in.dto.ReservedCouponDTO;
import com.magambell.server.coupon.app.port.out.CouponReservationQueryPort;
import com.magambell.server.coupon.app.port.out.MemberCouponCommandPort;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.UserStatus;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class CouponReservationService implements CouponReservationUseCase {

    private final CouponReservationQueryPort couponReservationQueryPort;
    private final MemberCouponCommandPort memberCouponCommandPort;
    private final Clock clock;

    public CouponReservationService(CouponReservationQueryPort couponReservationQueryPort,
                                    MemberCouponCommandPort memberCouponCommandPort,
                                    @Qualifier("couponClock") Clock clock) {
        this.couponReservationQueryPort = couponReservationQueryPort;
        this.memberCouponCommandPort = memberCouponCommandPort;
        this.clock = clock;
    }

    @Override
    public ReservedCouponDTO reserveCoupon(Long memberCouponId, Order order) {
        if (memberCouponId == null || memberCouponId <= 0 || order == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_RESERVATION);
        }
        order.validateCouponReservation();
        if (order.getUser().getUserRole() != UserRole.CUSTOMER || order.getUser().getUserStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(ErrorCode.COUPON_RESERVATION_CUSTOMER_ONLY);
        }
        var coupon = couponReservationQueryPort.findOwnedCouponForUpdate(order.getUser().getId(), memberCouponId);
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        var amounts = coupon.reserveForOrder(order.getId(), order.getTotalPrice(), now);
        memberCouponCommandPort.flushChanges();
        return new ReservedCouponDTO(coupon, amounts);
    }
}
