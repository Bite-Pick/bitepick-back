package com.magambell.server.coupon.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.CouponRewardUseCase;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.app.port.in.dto.RewardCouponDTO;
import com.magambell.server.coupon.app.port.in.request.IssueRewardCouponServiceRequest;
import com.magambell.server.coupon.app.port.in.request.RevokeRewardCouponServiceRequest;
import com.magambell.server.coupon.app.port.out.CouponOrderQueryPort;
import com.magambell.server.coupon.app.port.out.CouponPolicyQueryPort;
import com.magambell.server.coupon.app.port.out.CouponReservationQueryPort;
import com.magambell.server.coupon.app.port.out.MemberCouponCommandPort;
import com.magambell.server.coupon.app.port.out.MemberCouponQueryPort;
import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.CouponPolicyVersion;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.RewardCouponOutcome;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.UserStatus;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class CouponRewardService implements CouponRewardUseCase {
    private final CouponPolicyUseCase couponPolicyUseCase;
    private final CouponPolicyQueryPort policyQueryPort;
    private final MemberCouponQueryPort memberCouponQueryPort;
    private final MemberCouponCommandPort memberCouponCommandPort;
    private final CouponOrderQueryPort couponOrderQueryPort;
    private final CouponReservationQueryPort couponReservationQueryPort;
    private final UserQueryPort userQueryPort;
    private final Clock clock;

    public CouponRewardService(CouponPolicyUseCase couponPolicyUseCase, CouponPolicyQueryPort policyQueryPort,
                               MemberCouponQueryPort memberCouponQueryPort,
                               MemberCouponCommandPort memberCouponCommandPort,
                               CouponOrderQueryPort couponOrderQueryPort,
                               CouponReservationQueryPort couponReservationQueryPort, UserQueryPort userQueryPort,
                               @Qualifier("couponClock") Clock clock) {
        this.couponPolicyUseCase = couponPolicyUseCase;
        this.policyQueryPort = policyQueryPort;
        this.memberCouponQueryPort = memberCouponQueryPort;
        this.memberCouponCommandPort = memberCouponCommandPort;
        this.couponOrderQueryPort = couponOrderQueryPort;
        this.couponReservationQueryPort = couponReservationQueryPort;
        this.userQueryPort = userQueryPort;
        this.clock = clock;
    }

    @Override
    public CouponPolicyDTO getIssuablePolicy(Long policyId) {
        CouponPolicyDTO policy = couponPolicyUseCase.getPolicy(policyId);
        validateIssuableAt(policy, now());
        return policy;
    }

    @Override
    public void validateLinkable(Long policyId) {
        CouponPolicyDTO policy = couponPolicyUseCase.getPolicy(policyId);
        LocalDateTime now = now();
        LocalDateTime startsAt = policy.terms().getIssuanceStartsAt();
        validateIssuableAt(policy, startsAt != null && startsAt.isAfter(now) ? startsAt : now);
    }

    private void validateIssuableAt(CouponPolicyDTO policy, LocalDateTime time) {
        validateRepeatable(policy.issuanceMode());
        if (!policy.issuanceEnabled()) {
            throw new InvalidRequestException(ErrorCode.COUPON_ISSUANCE_DISABLED);
        }
        policy.terms().validateIssuanceTime(time);
        policy.terms().calculateExpiresAt(time);
    }

    @Override
    public List<RewardCouponDTO> issueRewards(List<IssueRewardCouponServiceRequest> requests) {
        return issueAll(requests, false);
    }

    @Override
    public List<RewardCouponDTO> issuePromisedRewards(List<IssueRewardCouponServiceRequest> requests) {
        return issueAll(requests, true);
    }

    @Override
    public void revokeRewards(List<RevokeRewardCouponServiceRequest> requests) {
        requests.stream().sorted(Comparator.comparing(RevokeRewardCouponServiceRequest::memberCouponId))
                .forEach(request -> couponReservationQueryPort
                        .findOwnedCouponForUpdate(request.userId(), request.memberCouponId()).revoke(now()));
        memberCouponCommandPort.flushChanges();
    }

    @Override
    public MemberCouponDTO getRewardCoupon(Long userId, Long memberCouponId) {
        return MemberCouponDTO.from(couponOrderQueryPort.findOwnedCoupon(userId, memberCouponId), now());
    }

    private List<RewardCouponDTO> issueAll(List<IssueRewardCouponServiceRequest> requests, boolean promised) {
        // 일반 발급과 같은 순서(정책 -> 정책 버전 -> 회원)로, 각 단계 안에서는 ID순으로 모두 잠근 뒤 지급한다.
        // 추천인과 친구에게 서로 다른 정책을 지급하는 요청이 동시에 실행돼도 교착 상태가 되지 않는다.
        Map<PolicyVersionKey, CouponPolicyVersion> versions = new HashMap<>();
        requests.stream().map(PolicyVersionKey::from).distinct()
                .sorted(Comparator.comparing(PolicyVersionKey::policyId).thenComparing(PolicyVersionKey::versionNumber))
                .forEach(key -> {
                    policyQueryPort.findByIdForIssuance(key.policyId());
                    versions.put(key, policyQueryPort.findVersionForIssuance(key.policyId(), key.versionNumber()));
                });
        Map<Long, User> users = new HashMap<>();
        requests.stream().map(IssueRewardCouponServiceRequest::userId).distinct().sorted()
                .forEach(userId -> users.put(userId, userQueryPort.findByIdForUpdate(userId)));

        LocalDateTime now = now();
        return requests.stream()
                .map(request -> issue(request, versions.get(PolicyVersionKey.from(request)),
                        users.get(request.userId()), now, promised))
                .toList();
    }

    private RewardCouponDTO issue(IssueRewardCouponServiceRequest request, CouponPolicyVersion version, User user,
                                  LocalDateTime now, boolean promised) {
        var previous = memberCouponQueryPort.findByIssueRequest(
                request.userId(), request.issueSource(), request.issueRequestKey());
        if (previous.isPresent()) {
            MemberCoupon coupon = previous.get();
            if (!coupon.getPolicy().getId().equals(request.policyId())) {
                throw new InvalidRequestException(ErrorCode.COUPON_ISSUE_REQUEST_CONFLICT);
            }
            return new RewardCouponDTO(RewardCouponOutcome.ALREADY_ISSUED, MemberCouponDTO.from(coupon, now));
        }
        CouponPolicy policy = version.getPolicy();
        validateRepeatable(policy.getIssuanceMode());
        boolean unavailable = user.getUserRole() != UserRole.CUSTOMER || user.getUserStatus() != UserStatus.ACTIVE;
        if (promised) {
            if (unavailable) {
                return new RewardCouponDTO(RewardCouponOutcome.RECIPIENT_UNAVAILABLE, null);
            }
            if (version.getTerms().isExpiredAt(now)) {
                return new RewardCouponDTO(RewardCouponOutcome.COUPON_EXPIRED, null);
            }
        } else {
            if (unavailable) {
                throw new InvalidRequestException(ErrorCode.COUPON_CUSTOMER_ONLY);
            }
            if (!policy.isIssuanceEnabled()) {
                throw new InvalidRequestException(ErrorCode.COUPON_ISSUANCE_DISABLED);
            }
            version.getTerms().validateIssuanceTime(now);
        }
        MemberCoupon coupon = MemberCoupon.create(user, version, request.issueSource(), request.issueRequestKey(),
                now, version.getTerms().calculateExpiresAt(now));
        return new RewardCouponDTO(RewardCouponOutcome.ISSUED,
                MemberCouponDTO.from(memberCouponCommandPort.save(coupon), now));
    }

    private void validateRepeatable(CouponIssuanceMode issuanceMode) {
        // 회원당 한 번만 지급하는 일반 쿠폰의 규칙을 보상 지급이 우회하지 않도록 한다.
        if (issuanceMode != CouponIssuanceMode.REPEATABLE) {
            throw new InvalidRequestException(ErrorCode.REWARD_COUPON_POLICY_NOT_REPEATABLE);
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    private record PolicyVersionKey(Long policyId, int versionNumber) {
        private static PolicyVersionKey from(IssueRewardCouponServiceRequest request) {
            return new PolicyVersionKey(request.policyId(), request.policyVersionNumber());
        }
    }
}
