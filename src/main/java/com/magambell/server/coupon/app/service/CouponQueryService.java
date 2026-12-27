package com.magambell.server.coupon.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.common.exception.UnauthorizedException;
import com.magambell.server.coupon.app.port.in.CouponQueryUseCase;
import com.magambell.server.coupon.app.port.in.dto.MemberCouponPageDTO;
import com.magambell.server.coupon.app.port.in.request.MemberCouponListServiceRequest;
import com.magambell.server.coupon.app.port.out.MemberCouponQueryPort;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CouponQueryService implements CouponQueryUseCase {

    private final MemberCouponQueryPort memberCouponQueryPort;
    private final UserQueryPort userQueryPort;
    private final Clock clock;

    public CouponQueryService(MemberCouponQueryPort memberCouponQueryPort, UserQueryPort userQueryPort,
                              @Qualifier("couponClock") Clock clock) {
        this.memberCouponQueryPort = memberCouponQueryPort;
        this.userQueryPort = userQueryPort;
        this.clock = clock;
    }

    @Override
    public MemberCouponPageDTO getMemberCoupons(MemberCouponListServiceRequest request, Long userId) {
        if (request == null || userId == null || userId <= 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_QUERY);
        }
        User user = userQueryPort.findById(userId);
        if (user.getUserRole() != UserRole.CUSTOMER) {
            throw new UnauthorizedException(ErrorCode.COUPON_CUSTOMER_NO_ACCESS);
        }
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        return MemberCouponPageDTO.from(memberCouponQueryPort.getMemberCoupons(userId, request.status(), now,
                PageRequest.of(request.page() - 1, request.size())));
    }
}
