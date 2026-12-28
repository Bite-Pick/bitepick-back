package com.magambell.server.rewardcode.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.magambell.server.auth.app.port.in.request.SocialLoginServiceRequest;
import com.magambell.server.auth.app.service.AuthService;
import com.magambell.server.auth.app.service.JwtService;
import com.magambell.server.auth.domain.ProviderType;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.CustomException;
import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.domain.CouponTestFixture;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponValidityType;
import com.magambell.server.rewardcode.app.port.in.PersonalRewardCodeUseCase;
import com.magambell.server.rewardcode.app.port.in.SignupRewardUseCase;
import com.magambell.server.rewardcode.domain.entity.Referral;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.user.app.dto.OAuthUserInfo;
import com.magambell.server.user.app.port.in.UserUseCase;
import com.magambell.server.user.app.port.in.dto.UserEmailDTO;
import com.magambell.server.user.app.port.in.request.RegisterServiceRequest;
import com.magambell.server.user.app.port.out.OAuthClient;
import com.magambell.server.user.app.port.out.UserCommandPort;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.entity.UserEmail;
import com.magambell.server.user.domain.enums.SignupSource;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.VerificationStatus;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 실제 가입 서비스에서 개인 코드 발급과 친구 코드 등록이 가입과 함께 확정되거나 취소되는지 검증한다. */
@SpringBootTest
@ActiveProfiles("test")
class SignupRewardIntegrationTest {
    private static final String EMAIL = "new-friend@example.com";

    @Autowired private UserUseCase userUseCase;
    @Autowired private PersonalRewardCodeUseCase personalRewardCodeUseCase;
    @Autowired private SignupRewardUseCase signupRewardUseCase;
    @Autowired private CouponPolicyUseCase policyUseCase;
    @Autowired private UserQueryPort userQueryPort;
    @Autowired private UserCommandPort userCommandPort;
    @Autowired private JwtService jwtService;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;

    private User inviter;
    private String inviterCode;

    @BeforeEach
    void setUp() {
        clean();
        var policy = policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(CouponIssuanceMode.REPEATABLE,
                CouponTestFixture.terms().validityType(CouponValidityType.DAYS_AFTER_ISSUE).fixedExpiryDate(null)
                        .validityDays(7).issuanceStartsAt(null).issuanceEndsAt(null).build()));
        inviter = customer("inviter");
        tx(() -> {
            entityManager.persist(inviter);
            entityManager.persist(ReferralRewardSetting.builder().versionNumber(1).enabled(true)
                    .registrationInviterPolicyId(policy.policyId())
                    .registrationRegistrantPolicyId(policy.policyId()).build());
        });
        inviterCode = personalRewardCodeUseCase.getMyCode(inviter.getId()).code();
    }

    @AfterEach
    void clean() {
        tx(() -> List.of("RewardGrant", "Referral", "CodeRegistration", "RewardCode", "ReferralRewardSetting", "CouponHistory",
                        "MemberCoupon", "CouponPolicyVersion", "CouponPolicy", "RefreshToken", "UserSocialAccount", "UserEmail")
                .forEach(name -> entityManager.createQuery("delete from " + name).executeUpdate()));
        tx(() -> entityManager.createQuery("delete from User where email in (:emails)")
                .setParameter("emails", List.of(EMAIL, "inviter@example.com")).executeUpdate());
    }

    @Test
    @DisplayName("이메일 가입 시 개인 코드를 발급하고, 친구 코드를 입력하면 양쪽에 1차 쿠폰을 지급한다")
    void registersReferralWithEmailSignup() {
        registerByEmail(UserRole.CUSTOMER, inviterCode.toLowerCase());

        User friend = newMember();
        assertThat(personalRewardCodeUseCase.getMyCode(friend.getId()).code()).isNotEqualTo(inviterCode);
        assertThat(find(RewardCode.class)).hasSize(2);
        assertThat(find(Referral.class)).singleElement().satisfies(referral -> {
            assertThat(referral.getInviterId()).isEqualTo(inviter.getId());
            assertThat(referral.getInviteeId()).isEqualTo(friend.getId());
        });
        assertThat(entityManager.createQuery("select c.user.id from MemberCoupon c", Long.class).getResultList())
                .containsExactlyInAnyOrder(inviter.getId(), friend.getId());
    }

    @Test
    @DisplayName("친구 코드를 비워 두면 개인 코드만 발급하고 가입한다")
    void signsUpWithoutReferralCode() {
        registerByEmail(UserRole.CUSTOMER, " ");
        assertThat(find(RewardCode.class)).extracting(RewardCode::getOwnerId).contains(newMember().getId());
        assertThat(find(Referral.class)).isEmpty();
    }

    @Test
    @DisplayName("등록할 수 없는 친구 코드이면 회원·개인 코드를 만들지 않고, 인증번호를 그대로 사용해 다시 가입할 수 있다")
    void rollsBackSignupWhenReferralIsInvalid() {
        assertRejected(() -> registerByEmail(UserRole.CUSTOMER, "NONE2222"), ErrorCode.REWARD_CODE_NOT_FOUND);
        assertThat(members()).isEmpty();
        assertThat(find(RewardCode.class)).hasSize(1);
        assertThat(find(UserEmail.class)).hasSize(1);

        userUseCase.register(request(UserRole.CUSTOMER, null));
        assertThat(members()).hasSize(1);
    }

    @Test
    @DisplayName("사장님 가입에는 개인 코드를 발급하지 않으며 친구 코드를 입력하면 거부한다")
    void excludesOwner() {
        assertRejected(() -> registerByEmail(UserRole.OWNER, inviterCode), ErrorCode.REFERRAL_CUSTOMER_ONLY);
        assertThat(members()).isEmpty();

        userUseCase.register(request(UserRole.OWNER, null));
        assertThat(members()).hasSize(1);
        assertThat(find(RewardCode.class)).hasSize(1);
    }

    @Test
    @DisplayName("소셜 가입도 친구 코드를 등록하고, 이후 로그인에서 입력한 친구 코드는 무시한다")
    void registersReferralWithSocialSignupOnly() {
        OAuthClient kakao = mock(OAuthClient.class);
        when(kakao.getProviderType()).thenReturn(ProviderType.KAKAO);
        when(kakao.getUserInfo(anyString())).thenReturn(new OAuthUserInfo("social-id", EMAIL, ProviderType.KAKAO));
        AuthService authService = new AuthService(List.of(kakao), userQueryPort, userCommandPort, jwtService, signupRewardUseCase);

        assertRejected(() -> tx(() -> authService.loginOrSignUp(socialRequest("NONE2222"))), ErrorCode.REWARD_CODE_NOT_FOUND);
        assertThat(members()).isEmpty();
        tx(() -> authService.loginOrSignUp(socialRequest(inviterCode)));
        tx(() -> authService.loginOrSignUp(socialRequest("NONE2222")));

        assertThat(members()).hasSize(1);
        assertThat(find(Referral.class)).hasSize(1);
        assertThat(find(MemberCoupon.class)).hasSize(2);
    }

    private void registerByEmail(UserRole role, String referralCode) {
        tx(() -> entityManager.persist(new UserEmailDTO(EMAIL, "code", VerificationStatus.REGISTER).toUserEmail()));
        userUseCase.register(request(role, referralCode));
    }

    private RegisterServiceRequest request(UserRole role, String referralCode) {
        return new RegisterServiceRequest(EMAIL, "Qwer1234!!", "친구", "01012341234", role, "code",
                SignupSource.REFERRAL, null, referralCode);
    }

    private SocialLoginServiceRequest socialRequest(String referralCode) {
        return new SocialLoginServiceRequest(ProviderType.KAKAO, "auth", "친구", "추천받은친구", "01012341234",
                UserRole.CUSTOMER, SignupSource.REFERRAL, null, referralCode);
    }

    private User newMember() {
        return members().getFirst();
    }

    private List<User> members() {
        return entityManager.createQuery("from User where email = :email", User.class)
                .setParameter("email", EMAIL).getResultList();
    }

    private <T> List<T> find(Class<T> type) {
        return entityManager.createQuery("from " + type.getSimpleName(), type).getResultList();
    }

    private void tx(Runnable action) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> action.run());
    }

    private void assertRejected(ThrowingCallable action, ErrorCode expected) {
        assertThatThrownBy(action).isInstanceOf(CustomException.class)
                .extracting("errorCode").isEqualTo(expected.name());
    }
}
