package com.magambell.server.coupon.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.DuplicateException;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.app.port.in.CouponIssueUseCase;
import com.magambell.server.coupon.app.port.in.dto.IssuedCouponDTO;
import com.magambell.server.coupon.app.port.in.request.IssueCouponServiceRequest;
import com.magambell.server.coupon.app.port.out.CouponPolicyQueryPort;
import com.magambell.server.coupon.app.port.out.MemberCouponCommandPort;
import com.magambell.server.coupon.app.port.out.MemberCouponQueryPort;
import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.CouponPolicyVersion;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.UserStatus;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CouponIssueService implements CouponIssueUseCase {

    private final CouponPolicyQueryPort policyQueryPort;
    private final MemberCouponQueryPort memberCouponQueryPort;
    private final MemberCouponCommandPort memberCouponCommandPort;
    private final UserQueryPort userQueryPort;
    private final Clock clock;

    public CouponIssueService(CouponPolicyQueryPort policyQueryPort, MemberCouponQueryPort memberCouponQueryPort,
                              MemberCouponCommandPort memberCouponCommandPort, UserQueryPort userQueryPort,
                              @Qualifier("couponClock") Clock clock) {
        this.policyQueryPort = policyQueryPort;
        this.memberCouponQueryPort = memberCouponQueryPort;
        this.memberCouponCommandPort = memberCouponCommandPort;
        this.userQueryPort = userQueryPort;
        this.clock = clock;
    }

    @Override
    public IssuedCouponDTO issueCoupon(IssueCouponServiceRequest request) {
        if (request == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_MEMBER_COUPON);
        }
        // 잠금 순서: 정책(공유) -> 정책 버전(SQL 잠금) -> 수신 회원(배타) -> 기존 지급 내역.
        // 버전 잠금을 먼저 획득해 동일 정책의 미존재 지급 내역 조회 후 삽입 경쟁을 피한다.
        CouponPolicy policy = policyQueryPort.findByIdForIssuance(request.policyId());
        CouponPolicyVersion version = policyQueryPort.findVersionForIssuance(
                request.policyId(), policy.getLatestVersionNumber());
        User user = userQueryPort.findByIdForUpdate(request.userId());
        if (user.getUserRole() != UserRole.CUSTOMER || user.getUserStatus() != UserStatus.ACTIVE) {
            throw new InvalidRequestException(ErrorCode.COUPON_CUSTOMER_ONLY);
        }

        Optional<MemberCoupon> previous = memberCouponQueryPort.findByIssueRequest(
                request.userId(), request.issueSource(), request.issueRequestKey());
        if (previous.isPresent()) {
            MemberCoupon coupon = previous.get();
            if (!coupon.getPolicy().getId().equals(request.policyId())) {
                throw new InvalidRequestException(ErrorCode.COUPON_ISSUE_REQUEST_CONFLICT);
            }
            // 이미 지급한 요청은 정책 변경·중단·기간 종료 뒤에도 기존 결과를 반환한다.
            return IssuedCouponDTO.from(coupon);
        }

        if (!policy.isIssuanceEnabled()) {
            throw new InvalidRequestException(ErrorCode.COUPON_ISSUANCE_DISABLED);
        }
        if (policy.getIssuanceMode() == CouponIssuanceMode.SINGLE_PER_MEMBER
                && memberCouponQueryPort.existsByUserAndPolicy(request.userId(), request.policyId())) {
            throw new DuplicateException(ErrorCode.COUPON_ALREADY_ISSUED);
        }

        LocalDateTime issuedAt = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        version.getTerms().validateIssuanceTime(issuedAt);
        LocalDateTime expiresAt = version.getTerms().calculateExpiresAt(issuedAt);
        MemberCoupon coupon = MemberCoupon.create(user, version, request.issueSource(), request.issueRequestKey(),
                issuedAt, expiresAt);
        return IssuedCouponDTO.from(memberCouponCommandPort.save(coupon));
    }
}
