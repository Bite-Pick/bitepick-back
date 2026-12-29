package com.magambell.server.rewardcode.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.CustomException;
import com.magambell.server.coupon.adapter.out.persistence.CouponOrderQueryAdapter;
import com.magambell.server.coupon.adapter.out.persistence.CouponPolicyCommandAdapter;
import com.magambell.server.coupon.adapter.out.persistence.CouponPolicyQueryAdapter;
import com.magambell.server.coupon.adapter.out.persistence.CouponReservationQueryAdapter;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponCommandAdapter;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponQueryAdapter;
import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.app.service.CouponPolicyService;
import com.magambell.server.coupon.app.service.CouponRewardService;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.rewardcode.adapter.out.persistence.ReferralQueryAdapter;
import com.magambell.server.rewardcode.adapter.out.persistence.ReferralRewardSettingCommandAdapter;
import com.magambell.server.rewardcode.app.port.in.ReferralRewardSettingUseCase;
import com.magambell.server.rewardcode.app.port.in.dto.ReferralRewardSettingDTO;
import com.magambell.server.rewardcode.app.port.in.request.CreateReferralRewardSettingServiceRequest;
import com.magambell.server.rewardcode.app.port.out.ReferralRewardSettingCommandPort;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import com.magambell.server.user.adapter.out.persistence.UserQueryAdapter;
import java.time.Clock;
import java.time.ZoneOffset;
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
@Import({QuerydslConfig.class, JpaAuditingConfig.class, ReferralRewardSettingService.class, ReferralQueryAdapter.class,
        ReferralRewardSettingCommandAdapter.class, UserQueryAdapter.class, CouponPolicyService.class,
        CouponRewardService.class, CouponPolicyQueryAdapter.class, CouponPolicyCommandAdapter.class,
        CouponOrderQueryAdapter.class, CouponReservationQueryAdapter.class, MemberCouponQueryAdapter.class,
        MemberCouponCommandAdapter.class})
class ReferralRewardSettingServiceTest {

    @Autowired private ReferralRewardSettingUseCase settingUseCase;
    @Autowired private ReferralRewardSettingCommandPort settingCommandPort;
    @Autowired private CouponPolicyUseCase policyUseCase;
    @MockBean(name = "couponClock") private Clock clock;

    private Long policyId;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(ISSUED_AT.toInstant(ZoneOffset.UTC));
        policyId = createPolicy(CouponIssuanceMode.REPEATABLE);
    }

    @Test
    @DisplayName("변경할 때마다 새 버전을 추가하고 과거 설정은 그대로 조회된다")
    void addsVersions() {
        assertRejected(settingUseCase::getCurrent, ErrorCode.REFERRAL_REWARD_SETTING_NOT_FOUND);

        settingUseCase.createVersion(request(true, policyId, null, null, policyId));
        settingUseCase.createVersion(request(true, null, policyId, null, null));

        ReferralRewardSettingDTO current = settingUseCase.getCurrent();
        assertThat(current.versionNumber()).isEqualTo(2);
        assertThat(current.registrationInviterPolicy()).isNull();
        assertThat(current.registrationFriendPolicy().policyId()).isEqualTo(policyId);
        ReferralRewardSettingDTO previous = settingUseCase.getVersion(1);
        assertThat(previous.registrationInviterPolicy().policyId()).isEqualTo(policyId);
        assertThat(previous.firstOrderInviterPolicy()).isNull();
        assertThat(previous.firstOrderFriendPolicy().policyId()).isEqualTo(policyId);
        assertThat(settingUseCase.getVersions(1, 1)).extracting(ReferralRewardSettingDTO::versionNumber).containsExactly(2);
        assertThat(settingUseCase.getVersions(2, 1)).extracting(ReferralRewardSettingDTO::versionNumber).containsExactly(1);
        assertRejected(() -> settingUseCase.getVersion(3), ErrorCode.REFERRAL_REWARD_SETTING_NOT_FOUND);
    }

    @Test
    @DisplayName("운영을 허용할 때는 지금 보상으로 지급할 수 있는 정책만 연결한다")
    void validatesLinkedPolicies() {
        Long single = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);
        Long ended = policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(CouponIssuanceMode.REPEATABLE,
                terms().issuanceEndsAt(ISSUED_AT).build())).policyId();
        Long stopped = createPolicy(CouponIssuanceMode.REPEATABLE);
        policyUseCase.changeIssuanceStatus(stopped, false);

        assertRejected(() -> create(true, single), ErrorCode.REWARD_COUPON_POLICY_NOT_REPEATABLE);
        assertRejected(() -> create(true, ended), ErrorCode.COUPON_OUTSIDE_ISSUANCE_PERIOD);
        assertRejected(() -> create(true, stopped), ErrorCode.COUPON_ISSUANCE_DISABLED);
        assertRejected(() -> create(true, 999L), ErrorCode.COUPON_POLICY_NOT_FOUND);
        assertRejected(() -> create(true, null), ErrorCode.INVALID_REFERRAL_REWARD_SETTING);
        assertRejected(settingUseCase::getCurrent, ErrorCode.REFERRAL_REWARD_SETTING_NOT_FOUND);
    }

    @Test
    @DisplayName("연결한 정책의 발급이 중단된 뒤에도 친구 추천 운영을 중단할 수 있다")
    void disablesWithStoppedPolicy() {
        create(true, policyId);
        policyUseCase.changeIssuanceStatus(policyId, false);

        ReferralRewardSettingDTO disabled = create(false, policyId);

        assertThat(disabled.versionNumber()).isEqualTo(2);
        assertThat(disabled.enabled()).isFalse();
        assertThat(disabled.registrationInviterPolicy().issuanceEnabled()).isFalse();
        assertThat(create(false, null).versionNumber()).isEqualTo(3);
        assertRejected(() -> create(false, 999L), ErrorCode.COUPON_POLICY_NOT_FOUND);
    }

    @Test
    @DisplayName("같은 버전이 동시에 저장되면 나중 요청에 충돌을 알린다")
    void rejectsConcurrentVersion() {
        create(true, policyId);
        assertRejected(() -> settingCommandPort.save(ReferralRewardSetting.builder().versionNumber(1).enabled(false).build()),
                ErrorCode.REFERRAL_REWARD_SETTING_CONFLICT);
    }

    private ReferralRewardSettingDTO create(boolean enabled, Long registrationInviterPolicyId) {
        return settingUseCase.createVersion(request(enabled, registrationInviterPolicyId, null, null, null));
    }

    private CreateReferralRewardSettingServiceRequest request(boolean enabled, Long firstInviter, Long firstFriend,
                                                              Long secondInviter, Long secondFriend) {
        return new CreateReferralRewardSettingServiceRequest(enabled, firstInviter, firstFriend, secondInviter, secondFriend);
    }

    private Long createPolicy(CouponIssuanceMode mode) {
        return policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(mode, terms().build())).policyId();
    }

    private void assertRejected(ThrowingCallable action, ErrorCode expected) {
        assertThatThrownBy(action).isInstanceOf(CustomException.class).extracting("errorCode").isEqualTo(expected.name());
    }
}
