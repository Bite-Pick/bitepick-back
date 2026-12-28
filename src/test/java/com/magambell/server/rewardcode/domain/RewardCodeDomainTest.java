package com.magambell.server.rewardcode.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.CustomException;
import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import com.magambell.server.rewardcode.domain.enums.RewardCancelReason;
import com.magambell.server.rewardcode.domain.enums.RewardGrantStatus;
import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.enums.RewardStage;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import java.time.LocalDateTime;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class RewardCodeDomainTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 3, 0);

    @Test
    @DisplayName("코드는 앞뒤 공백을 제거하고 대문자로 통일한다")
    void normalizesCode() {
        assertThat(new RewardCodeText("  ab2cd3ef\n").value()).isEqualTo("AB2CD3EF");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "ABC", "ABCDEFGHIJKLMNOPQRSTU", "AB CD", "AB-CD", "바이트픽코드"})
    @DisplayName("허용하지 않는 문자와 길이는 거부한다")
    void rejectsInvalidCode(String input) {
        assertError(() -> new RewardCodeText(input), ErrorCode.INVALID_REWARD_CODE);
    }

    @RepeatedTest(20)
    @DisplayName("자동 생성 코드는 8자리이며 헷갈리는 문자를 포함하지 않는다")
    void generatesReadablePersonalCode() {
        assertThat(RewardCodeText.randomPersonal().value()).matches("[2-9A-HJKMNP-Z]{8}");
    }

    @Test
    @DisplayName("등록 가능 기간은 시작 시각을 포함하고 종료 시각을 포함하지 않는다")
    void validatesRegistrationPeriod() {
        RewardCode code = RewardCode.promotion(new RewardCodeText("WELCOME"), 1L, NOW, NOW.plusDays(1), 10);

        code.validateRegistrable(NOW);
        code.validateRegistrable(NOW.plusDays(1).minusNanos(1));
        assertError(() -> code.validateRegistrable(NOW.minusNanos(1)), ErrorCode.REWARD_CODE_OUTSIDE_PERIOD);
        assertError(() -> code.validateRegistrable(NOW.plusDays(1)), ErrorCode.REWARD_CODE_OUTSIDE_PERIOD);
        code.deactivate();
        assertError(() -> code.validateRegistrable(NOW), ErrorCode.REWARD_CODE_INACTIVE);
    }

    @Test
    @DisplayName("지급할 쿠폰이 없는 활성 혜택 설정은 만들 수 없고, 중단 설정은 만들 수 있다")
    void validatesRewardSetting() {
        assertError(() -> ReferralRewardSetting.builder().versionNumber(1).enabled(true).build(),
                ErrorCode.INVALID_REFERRAL_REWARD_SETTING);
        assertThat(ReferralRewardSetting.builder().versionNumber(1).enabled(false).build().isEnabled()).isFalse();
    }

    @Test
    @DisplayName("단계와 대상별로 설정한 쿠폰 정책을 반환하고 지급 대상이 아니면 null을 반환한다")
    void resolvesPolicyByStageAndRole() {
        var setting = ReferralRewardSetting.builder().versionNumber(1).enabled(true)
                .registrationRegistrantPolicyId(10L).firstOrderInviterPolicyId(20L).firstOrderRegistrantPolicyId(30L).build();

        assertThat(setting.policyIdFor(RewardStage.REGISTRATION, RewardRecipientRole.INVITER)).isNull();
        assertThat(setting.policyIdFor(RewardStage.REGISTRATION, RewardRecipientRole.REGISTRANT)).isEqualTo(10L);
        assertThat(setting.policyIdFor(RewardStage.FIRST_ORDER, RewardRecipientRole.INVITER)).isEqualTo(20L);
        assertThat(setting.policyIdFor(RewardStage.FIRST_ORDER, RewardRecipientRole.REGISTRANT)).isEqualTo(30L);
    }

    @Test
    @DisplayName("본인의 추천코드는 등록할 수 없다")
    void rejectsSelfReferral() {
        RewardCode code = RewardCode.personal(RewardCodeText.randomPersonal(), 1L);
        assertError(() -> CodeRegistration.referral(code, 1L, setting(), NOW), ErrorCode.SELF_REFERRAL_NOT_ALLOWED);
    }

    @Test
    @DisplayName("2차 보상은 한 번만 지급하고 한 번만 회수하며, 회수한 뒤 다시 지급할 수 없다")
    void issuesAndRevokesFirstOrderRewardOnce() {
        RewardGrant grant = pendingGrant();
        assertThat(grant.revoke(NOW)).isFalse();

        grant.issueForFirstOrder(100L, 200L, NOW);
        assertThat(grant.getStatus()).isEqualTo(RewardGrantStatus.ISSUED);
        assertThat(grant.getSourceOrderId()).isEqualTo(200L);
        assertError(() -> grant.issueForFirstOrder(101L, 201L, NOW), ErrorCode.INVALID_REWARD_GRANT);

        assertThat(grant.revoke(NOW.plusDays(1))).isTrue();
        assertThat(grant.revoke(NOW.plusDays(2))).isFalse();
        assertThat(grant.getRevokedAt()).isEqualTo(NOW.plusDays(1));
        assertError(() -> grant.issueForFirstOrder(101L, 201L, NOW), ErrorCode.INVALID_REWARD_GRANT);
    }

    @Test
    @DisplayName("지급 없이 종료한 2차 보상은 다시 지급할 수 없다")
    void canceledRewardIsFinal() {
        RewardGrant grant = pendingGrant();
        grant.cancelForFirstOrder(RewardCancelReason.RECIPIENT_UNAVAILABLE, 200L, NOW);

        assertThat(grant.getStatus()).isEqualTo(RewardGrantStatus.CANCELED);
        assertThat(grant.revoke(NOW)).isFalse();
        assertError(() -> grant.issueForFirstOrder(100L, 200L, NOW), ErrorCode.INVALID_REWARD_GRANT);
    }

    private RewardGrant pendingGrant() {
        var registration = CodeRegistration.referral(
                RewardCode.personal(RewardCodeText.randomPersonal(), 1L), 2L, setting(), NOW);
        return RewardGrant.awaitingFirstOrder(registration, RewardRecipientRole.INVITER, 10L, 1);
    }

    private ReferralRewardSetting setting() {
        return ReferralRewardSetting.builder().versionNumber(1).enabled(true).registrationRegistrantPolicyId(10L).build();
    }

    private void assertError(ThrowingCallable action, ErrorCode expected) {
        assertThatThrownBy(action).isInstanceOf(CustomException.class)
                .extracting("errorCode").isEqualTo(expected.name());
    }
}
