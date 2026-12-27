package com.magambell.server.coupon.domain.repository;

import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface MemberCouponRepository extends JpaRepository<MemberCoupon, Long>, MemberCouponRepositoryCustom {

    // 회원 잠금 획득 후 현재 읽기를 사용해 상위 트랜잭션의 과거 스냅샷에도 영향받지 않는다.
    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<MemberCoupon> findByUserIdAndIssueSourceAndIssueRequestKey(
            Long userId, CouponIssueSource issueSource, String issueRequestKey);

    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<MemberCoupon> findFirstByUserIdAndPolicyId(Long userId, Long policyId);
}
