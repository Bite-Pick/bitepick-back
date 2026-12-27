package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.coupon.app.port.out.MemberCouponQueryPort;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import com.magambell.server.coupon.domain.repository.MemberCouponRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Adapter
@RequiredArgsConstructor
public class MemberCouponQueryAdapter implements MemberCouponQueryPort {

    private final MemberCouponRepository memberCouponRepository;

    @Override
    public Optional<MemberCoupon> findByIssueRequest(Long userId, CouponIssueSource source, String requestKey) {
        return memberCouponRepository.findByUserIdAndIssueSourceAndIssueRequestKey(userId, source, requestKey);
    }

    @Override
    public boolean existsByUserAndPolicy(Long userId, Long policyId) {
        return memberCouponRepository.findFirstByUserIdAndPolicyId(userId, policyId).isPresent();
    }

    @Override
    public Page<MemberCouponDTO> getMemberCoupons(Long userId, MemberCouponStatus status, LocalDateTime now,
                                                  Pageable pageable) {
        return memberCouponRepository.getMemberCoupons(userId, status, now, pageable)
                .map(coupon -> MemberCouponDTO.from(coupon, now));
    }

    @Override
    public List<MemberCoupon> findExpiredAvailableForUpdate(LocalDateTime now, int limit) {
        return memberCouponRepository.findExpiredAvailableForUpdate(now, limit);
    }
}
