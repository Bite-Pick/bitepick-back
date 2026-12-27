package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.coupon.app.port.out.CouponReservationQueryPort;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.repository.MemberCouponRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Objects;
import lombok.RequiredArgsConstructor;

@Adapter
@RequiredArgsConstructor
public class CouponReservationQueryAdapter implements CouponReservationQueryPort {

    private final MemberCouponRepository memberCouponRepository;
    private final EntityManager entityManager;

    @Override
    public MemberCoupon findOwnedCouponForUpdate(Long userId, Long memberCouponId) {
        entityManager.flush();
        MemberCoupon coupon = memberCouponRepository.findById(memberCouponId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.MEMBER_COUPON_NOT_FOUND));
        if (!Objects.equals(coupon.getUser().getId(), userId)) {
            throw new NotFoundException(ErrorCode.MEMBER_COUPON_NOT_FOUND);
        }
        // 관리 중인 오래된 상태도 잠금을 얻은 시점의 상태로 갱신한다. 불변 정책 버전에는 잠금을 걸지 않는다.
        entityManager.refresh(coupon, LockModeType.PESSIMISTIC_WRITE);
        return coupon;
    }
}
