package com.magambell.server.coupon.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.EXPIRES_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.adapter.out.persistence.CouponOrderQueryAdapter;
import com.magambell.server.coupon.adapter.out.persistence.CouponPolicyCommandAdapter;
import com.magambell.server.coupon.adapter.out.persistence.CouponPolicyQueryAdapter;
import com.magambell.server.coupon.adapter.out.persistence.CouponReservationQueryAdapter;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponCommandAdapter;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponQueryAdapter;
import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.CouponRewardUseCase;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.app.port.in.dto.RewardCouponDTO;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.app.port.in.request.IssueRewardCouponServiceRequest;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.CouponValidityType;
import com.magambell.server.coupon.domain.enums.RewardCouponOutcome;
import com.magambell.server.coupon.domain.repository.MemberCouponRepository;
import com.magambell.server.user.adapter.out.persistence.UserQueryAdapter;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Import({QuerydslConfig.class, JpaAuditingConfig.class, CouponPolicyService.class, CouponRewardService.class,
        CouponPolicyQueryAdapter.class, CouponPolicyCommandAdapter.class, CouponOrderQueryAdapter.class,
        CouponReservationQueryAdapter.class,
        MemberCouponQueryAdapter.class, MemberCouponCommandAdapter.class, UserQueryAdapter.class})
class CouponRewardServiceIntegrationTest {

    @Autowired private CouponPolicyUseCase policyUseCase;
    @Autowired private CouponRewardUseCase rewardUseCase;
    @Autowired private MemberCouponRepository memberCouponRepository;
    @Autowired private UserRepository userRepository;
    @MockBean(name = "couponClock") private Clock clock;

    private User inviter;
    private User friend;

    @BeforeEach
    void setUp() {
        setTime(ISSUED_AT);
        inviter = userRepository.save(customer("inviter"));
        friend = userRepository.save(customer("friend"));
    }

    @Test
    @DisplayName("같은 정책도 지급 사유가 다르면 추가 발급하고, 같은 지급 요청은 기존 쿠폰을 반환한다")
    void issuesPerRewardAndReturnsPreviousResult() {
        var policy = createPolicy(CouponIssuanceMode.REPEATABLE);

        var first = rewardUseCase.issueRewards(List.of(request(inviter, policy, "friend-1"), request(friend, policy, "friend-1")));
        var second = rewardUseCase.issueRewards(List.of(request(inviter, policy, "friend-2")));
        var retried = rewardUseCase.issueRewards(List.of(request(inviter, policy, "friend-1")));

        assertThat(first).extracting(RewardCouponDTO::outcome).containsOnly(RewardCouponOutcome.ISSUED);
        assertThat(second.getFirst().coupon().memberCouponId()).isNotEqualTo(first.getFirst().coupon().memberCouponId());
        assertThat(retried.getFirst().outcome()).isEqualTo(RewardCouponOutcome.ALREADY_ISSUED);
        assertThat(retried.getFirst().coupon()).isEqualTo(first.getFirst().coupon());
        assertThat(rewardUseCase.getRewardCoupon(inviter.getId(), first.getFirst().coupon().memberCouponId()))
                .isEqualTo(first.getFirst().coupon());
        assertThat(memberCouponRepository.count()).isEqualTo(3);
    }

    @Test
    @DisplayName("회원당 한 번만 지급하는 정책은 보상에 사용할 수 없다")
    void rejectsSinglePolicy() {
        var policy = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);

        assertError(() -> rewardUseCase.getIssuablePolicy(policy.policyId()), ErrorCode.REWARD_COUPON_POLICY_NOT_REPEATABLE);
        assertError(() -> rewardUseCase.issueRewards(List.of(request(friend, policy, "key"))),
                ErrorCode.REWARD_COUPON_POLICY_NOT_REPEATABLE);
        assertThat(memberCouponRepository.count()).isZero();
    }

    @Test
    @DisplayName("즉시 지급은 발급 중단과 발급 기간을 확인한다")
    void validatesImmediateReward() {
        var policy = createPolicy(CouponIssuanceMode.REPEATABLE);
        setTime(ISSUED_AT.plusDays(1));
        assertError(() -> rewardUseCase.getIssuablePolicy(policy.policyId()), ErrorCode.COUPON_OUTSIDE_ISSUANCE_PERIOD);
        assertError(() -> rewardUseCase.issueRewards(List.of(request(friend, policy, "key"))),
                ErrorCode.COUPON_OUTSIDE_ISSUANCE_PERIOD);

        setTime(ISSUED_AT);
        policyUseCase.changeIssuanceStatus(policy.policyId(), false);
        assertError(() -> rewardUseCase.getIssuablePolicy(policy.policyId()), ErrorCode.COUPON_ISSUANCE_DISABLED);
        assertError(() -> rewardUseCase.issueRewards(List.of(request(friend, policy, "key"))),
                ErrorCode.COUPON_ISSUANCE_DISABLED);
    }

    @Test
    @DisplayName("약속한 보상은 정책이 바뀌거나 중단되고 발급 기간이 끝나도 당시 버전으로 지급한다")
    void issuesPromisedVersion() {
        var promised = createPolicy(CouponIssuanceMode.REPEATABLE);
        policyUseCase.revisePolicy(promised.policyId(), terms().discountValue(500).build());
        policyUseCase.changeIssuanceStatus(promised.policyId(), false);
        setTime(ISSUED_AT.plusDays(1));

        var result = rewardUseCase.issuePromisedRewards(List.of(request(friend, promised, "key"))).getFirst();

        assertThat(result.outcome()).isEqualTo(RewardCouponOutcome.ISSUED);
        assertThat(result.coupon().discountValue()).isEqualTo(promised.terms().getDiscountValue());
        assertThat(result.coupon().expiresAt()).isEqualTo(EXPIRES_AT);
    }

    @Test
    @DisplayName("약속한 쿠폰의 사용 기한이 지났으면 지급하지 않고 결과로 알린다")
    void reportsExpiredPromise() {
        var expired = createPolicy(CouponIssuanceMode.REPEATABLE);
        var relative = policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(CouponIssuanceMode.REPEATABLE,
                terms().validityType(CouponValidityType.DAYS_AFTER_ISSUE).fixedExpiryDate(null).validityDays(7).build()));
        setTime(EXPIRES_AT);

        assertThat(rewardUseCase.issuePromisedRewards(
                List.of(request(inviter, expired, "key"), request(friend, relative, "key"))))
                .extracting(RewardCouponDTO::outcome)
                .containsExactly(RewardCouponOutcome.COUPON_EXPIRED, RewardCouponOutcome.ISSUED);
    }

    @Test
    @DisplayName("약속한 보상은 탈퇴 회원만 제외하고 지급하며, 즉시 지급은 전체를 거부한다")
    void handlesWithdrawnRecipient() {
        var policy = createPolicy(CouponIssuanceMode.REPEATABLE);
        inviter.withdraw();
        var requests = List.of(request(inviter, policy, "key"), request(friend, policy, "key"));

        assertThat(rewardUseCase.issuePromisedRewards(requests)).extracting(RewardCouponDTO::outcome)
                .containsExactly(RewardCouponOutcome.RECIPIENT_UNAVAILABLE, RewardCouponOutcome.ISSUED);
        assertError(() -> rewardUseCase.issueRewards(requests), ErrorCode.COUPON_CUSTOMER_ONLY);
    }

    private CouponPolicyDTO createPolicy(CouponIssuanceMode mode) {
        return policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(mode, terms().build()));
    }

    private IssueRewardCouponServiceRequest request(User user, CouponPolicyDTO policy, String key) {
        return new IssueRewardCouponServiceRequest(user.getId(), policy.policyId(), policy.versionNumber(),
                CouponIssueSource.REFERRAL, key);
    }

    private void setTime(LocalDateTime time) {
        when(clock.instant()).thenReturn(time.toInstant(ZoneOffset.UTC));
    }

    private void assertError(ThrowingCallable action, ErrorCode expected) {
        assertThatThrownBy(action).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo(expected.name());
    }
}
