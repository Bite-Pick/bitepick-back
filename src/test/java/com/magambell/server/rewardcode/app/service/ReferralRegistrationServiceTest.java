package com.magambell.server.rewardcode.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static com.magambell.server.coupon.domain.CouponTestFixture.user;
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
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.app.service.CouponPolicyService;
import com.magambell.server.coupon.app.service.CouponRewardService;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.rewardcode.adapter.out.persistence.CodeRegistrationCommandAdapter;
import com.magambell.server.rewardcode.adapter.out.persistence.ReferralQueryAdapter;
import com.magambell.server.rewardcode.adapter.out.persistence.RewardCodeQueryAdapter;
import com.magambell.server.rewardcode.app.port.in.ReferralRegistrationUseCase;
import com.magambell.server.rewardcode.domain.entity.CodeRegistration;
import com.magambell.server.rewardcode.domain.entity.Referral;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import com.magambell.server.rewardcode.domain.enums.RewardGrantStatus;
import com.magambell.server.rewardcode.domain.enums.RewardRecipientRole;
import com.magambell.server.rewardcode.domain.enums.RewardStage;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import com.magambell.server.user.adapter.out.persistence.UserQueryAdapter;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({QuerydslConfig.class, JpaAuditingConfig.class, ReferralRegistrationService.class, ReferralQueryAdapter.class,
        RewardCodeQueryAdapter.class, CodeRegistrationCommandAdapter.class, UserQueryAdapter.class,
        CouponPolicyService.class, CouponRewardService.class, CouponPolicyQueryAdapter.class, CouponPolicyCommandAdapter.class,
        CouponOrderQueryAdapter.class,
        CouponReservationQueryAdapter.class, MemberCouponQueryAdapter.class, MemberCouponCommandAdapter.class})
class ReferralRegistrationServiceTest {

    @Autowired private ReferralRegistrationUseCase registrationUseCase;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockBean(name = "couponClock") private Clock clock;

    @Autowired private CouponPolicyUseCase policyUseCase;

    private User inviter;
    private CouponPolicyDTO policy;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(ISSUED_AT.toInstant(ZoneOffset.UTC));
        policy = createPolicy(CouponIssuanceMode.REPEATABLE);
        saveSetting(1, true);
        inviter = save(customer("inviter"));
        savePersonalCode("AAAA2222", inviter);
    }

    @AfterEach
    void cleanCommittedFixtures() {
        tx(() -> List.of("RewardGrant", "Referral", "CodeRegistration", "RewardCode", "ReferralRewardSetting",
                "CouponHistory", "MemberCoupon", "CouponPolicyVersion", "CouponPolicy", "User")
                .forEach(name -> entityManager.createQuery("delete from " + name).executeUpdate()));
    }

    @Test
    @DisplayName("추천 관계와 등록 이력에 적용한 혜택 설정 버전을 저장하고, 한 추천인이 여러 친구를 추천할 수 있다")
    void savesReferralWithSettingVersion() {
        User first = save(customer("first"));
        saveSetting(2, true);
        User second = save(customer("second"));

        register(first, " aaaa2222 ");
        register(second, "AAAA2222");

        assertThat(find(Referral.class)).extracting(Referral::getInviterId).containsOnly(inviter.getId());
        assertThat(find(Referral.class)).extracting(Referral::getInviteeId)
                .containsExactlyInAnyOrder(first.getId(), second.getId());
        assertThat(entityManager.createQuery("select r.rewardSetting.versionNumber from CodeRegistration r", Integer.class)
                .getResultList()).containsExactly(2, 2);
        assertThat(find(CodeRegistration.class)).allSatisfy(registration ->
                assertThat(registration.getRegisteredAt()).isEqualTo(ISSUED_AT));
    }

    @Test
    @DisplayName("친구 코드는 다른 추천인의 코드로 바꾸거나 추가할 수 없다")
    void rejectsSecondReferral() {
        User friend = save(customer("friend"));
        savePersonalCode("BBBB2222", save(customer("other")));
        register(friend, "AAAA2222");

        assertRejected(() -> register(friend, "AAAA2222"), ErrorCode.REFERRAL_ALREADY_EXISTS);
        assertRejected(() -> register(friend, "BBBB2222"), ErrorCode.REFERRAL_ALREADY_EXISTS);
        assertThat(find(Referral.class)).hasSize(1);
    }

    @Test
    @DisplayName("본인 코드와 나를 추천받은 친구의 코드는 등록할 수 없다")
    void rejectsSelfAndMutualReferral() {
        User friend = save(customer("friend"));
        savePersonalCode("BBBB2222", friend);

        assertRejected(() -> register(inviter, "AAAA2222"), ErrorCode.SELF_REFERRAL_NOT_ALLOWED);
        register(friend, "AAAA2222");
        assertRejected(() -> register(inviter, "BBBB2222"), ErrorCode.MUTUAL_REFERRAL_NOT_ALLOWED);
        assertThat(find(Referral.class)).hasSize(1);
    }

    @Test
    @DisplayName("같은 이메일의 탈퇴 고객이나 다른 고객 계정이 있으면 신규 고객으로 보지 않는다")
    void rejectsExistingCustomerEmail() {
        User withdrawn = customer("rejoined");
        withdrawn.withdraw();
        save(withdrawn);
        User rejoined = save(customer("rejoined"));
        save(customer("two-accounts"));
        User secondAccount = save(customer("two-accounts"));

        assertRejected(() -> register(rejoined, "AAAA2222"), ErrorCode.REFERRAL_EXISTING_CUSTOMER);
        assertRejected(() -> register(secondAccount, "AAAA2222"), ErrorCode.REFERRAL_EXISTING_CUSTOMER);
        assertThat(find(CodeRegistration.class)).isEmpty();
    }

    @Test
    @DisplayName("같은 이메일의 사장님 계정만 있으면 신규 고객으로 등록할 수 있다")
    void acceptsFormerOwner() {
        save(user("owner", UserRole.OWNER));
        register(save(customer("owner")), "AAAA2222");
        assertThat(find(Referral.class)).hasSize(1);
    }

    @Test
    @DisplayName("사장님은 친구 코드를 등록할 수 없다")
    void rejectsOwner() {
        User owner = save(user("owner", UserRole.OWNER));
        assertRejected(() -> register(owner, "AAAA2222"), ErrorCode.REFERRAL_CUSTOMER_ONLY);
    }

    @Test
    @DisplayName("없는 코드, 바이트픽 코드, 중단된 코드, 탈퇴한 추천인의 코드를 구분해 거부한다")
    void rejectsUnusableCode() {
        User friend = save(customer("friend"));
        tx(() -> {
            entityManager.persist(RewardCode.promotion(new RewardCodeText("WELCOME"), 1L, null, null, null));
            RewardCode inactive = RewardCode.personal(new RewardCodeText("CCCC2222"), save(customer("inactive")).getId());
            inactive.deactivate();
            entityManager.persist(inactive);
        });
        User withdrawn = customer("withdrawn");
        withdrawn.withdraw();
        savePersonalCode("DDDD2222", save(withdrawn));

        assertRejected(() -> register(friend, "NONE2222"), ErrorCode.REWARD_CODE_NOT_FOUND);
        assertRejected(() -> register(friend, "WELCOME"), ErrorCode.REFERRAL_CODE_REQUIRED);
        assertRejected(() -> register(friend, "CCCC2222"), ErrorCode.REWARD_CODE_INACTIVE);
        assertRejected(() -> register(friend, "DDDD2222"), ErrorCode.REFERRAL_INVITER_UNAVAILABLE);
        assertRejected(() -> register(friend, "한글"), ErrorCode.INVALID_REWARD_CODE);
        assertThat(find(CodeRegistration.class)).isEmpty();
    }

    @Test
    @DisplayName("최신 혜택 설정이 중단 상태이면 이전 설정으로 등록하지 않는다")
    void rejectsWhenProgramIsStopped() {
        saveSetting(2, false);
        User friend = save(customer("friend"));
        assertRejected(() -> register(friend, "AAAA2222"), ErrorCode.REFERRAL_NOT_AVAILABLE);
    }

    @RepeatedTest(3)
    @DisplayName("서로의 코드를 동시에 등록해도 한 방향의 관계만 저장한다")
    void keepsOneDirectionForConcurrentMutualReferral() throws Exception {
        User other = save(customer("other"));
        savePersonalCode("BBBB2222", other);

        assertThat(registerTogether(inviter, "BBBB2222", other, "AAAA2222")).isEqualTo(1);
        assertThat(find(Referral.class)).hasSize(1);
        assertThat(find(CodeRegistration.class)).hasSize(1);
        assertThat(find(MemberCoupon.class)).hasSize(1);
    }

    @RepeatedTest(3)
    @DisplayName("한 친구가 두 코드를 동시에 등록해도 하나만 저장한다")
    void keepsOneReferralForConcurrentRequests() throws Exception {
        User friend = save(customer("friend"));
        savePersonalCode("BBBB2222", save(customer("other")));

        assertThat(registerTogether(friend, "AAAA2222", friend, "BBBB2222")).isEqualTo(1);
        assertThat(find(CodeRegistration.class)).hasSize(1);
    }

    @Test
    @DisplayName("등록 단계의 대상에게 1차 쿠폰을 지급하고, 첫 주문 단계는 당시 정책 버전으로 지급 대기를 남긴다")
    void issuesFirstRewardAndReservesSecondReward() {
        CouponPolicyDTO second = createPolicy(CouponIssuanceMode.REPEATABLE);
        second = policyUseCase.revisePolicy(second.policyId(), terms().discountValue(700).build());
        saveSetting(builder(2).registrationInviterPolicyId(policy.policyId())
                .registrationRegistrantPolicyId(policy.policyId()).firstOrderInviterPolicyId(second.policyId()).build());
        User friend = save(customer("friend"));

        register(friend, "AAAA2222");
        policyUseCase.revisePolicy(second.policyId(), terms().discountValue(900).build());

        assertThat(grants(RewardStage.REGISTRATION)).hasSize(2).allSatisfy(grant -> {
            assertThat(grant.getStatus()).isEqualTo(RewardGrantStatus.ISSUED);
            MemberCoupon coupon = entityManager.find(MemberCoupon.class, grant.getMemberCouponId());
            assertThat(coupon.getUser().getId()).isEqualTo(grant.getRecipientId());
            assertThat(coupon.getPolicy().getId()).isEqualTo(policy.policyId());
        });
        assertThat(grants(RewardStage.REGISTRATION)).extracting(RewardGrant::getRecipientId)
                .containsExactlyInAnyOrder(inviter.getId(), friend.getId());
        assertThat(grants(RewardStage.FIRST_ORDER)).singleElement().satisfies(grant -> {
            assertThat(grant.getStatus()).isEqualTo(RewardGrantStatus.PENDING);
            assertThat(grant.getRecipientRole()).isEqualTo(RewardRecipientRole.INVITER);
            assertThat(grant.getCouponPolicyVersionNumber()).isEqualTo(2);
            assertThat(grant.getMemberCouponId()).isNull();
        });
    }

    @Test
    @DisplayName("추천인은 초대한 친구 수만큼 같은 정책의 쿠폰을 받는다")
    void rewardsInviterForEveryFriend() {
        for (String name : List.of("first", "second", "third")) {
            register(save(customer(name)), "AAAA2222");
        }
        assertThat(find(MemberCoupon.class)).hasSize(3)
                .allSatisfy(coupon -> assertThat(coupon.getUser().getId()).isEqualTo(inviter.getId()));
    }

    @Test
    @DisplayName("쿠폰을 하나라도 지급할 수 없으면 등록 이력·추천 관계·먼저 발급한 쿠폰을 모두 되돌린다")
    void rollsBackEverythingWhenRewardFails() {
        CouponPolicyDTO single = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);
        CouponPolicyDTO stopped = createPolicy(CouponIssuanceMode.REPEATABLE);
        policyUseCase.changeIssuanceStatus(stopped.policyId(), false);
        User friend = save(customer("friend"));

        saveSetting(builder(2).registrationInviterPolicyId(policy.policyId())
                .registrationRegistrantPolicyId(single.policyId()).build());
        assertRejected(() -> register(friend, "AAAA2222"), ErrorCode.REWARD_COUPON_POLICY_NOT_REPEATABLE);
        saveSetting(builder(3).registrationInviterPolicyId(policy.policyId())
                .firstOrderRegistrantPolicyId(stopped.policyId()).build());
        assertRejected(() -> register(friend, "AAAA2222"), ErrorCode.COUPON_ISSUANCE_DISABLED);

        assertThat(find(CodeRegistration.class)).isEmpty();
        assertThat(find(Referral.class)).isEmpty();
        assertThat(find(RewardGrant.class)).isEmpty();
        assertThat(find(MemberCoupon.class)).isEmpty();
    }

    @RepeatedTest(3)
    @DisplayName("한 추천인의 코드로 두 친구가 동시에 등록해도 각각의 보상을 지급한다")
    void rewardsConcurrentFriends() throws Exception {
        saveSetting(builder(2).registrationInviterPolicyId(policy.policyId())
                .registrationRegistrantPolicyId(createPolicy(CouponIssuanceMode.REPEATABLE).policyId()).build());

        assertThat(registerTogether(save(customer("first")), "AAAA2222", save(customer("second")), "AAAA2222"))
                .isEqualTo(2);
        assertThat(find(MemberCoupon.class)).hasSize(4);
        assertThat(grants(RewardStage.REGISTRATION)).hasSize(4);
    }

    private List<RewardGrant> grants(RewardStage stage) {
        return find(RewardGrant.class).stream().filter(grant -> grant.getStage() == stage).toList();
    }

    private CouponPolicyDTO createPolicy(CouponIssuanceMode mode) {
        return policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(mode, terms().build()));
    }

    private ReferralRewardSetting.ReferralRewardSettingBuilder builder(int version) {
        return ReferralRewardSetting.builder().versionNumber(version).enabled(true);
    }

    private void saveSetting(ReferralRewardSetting setting) {
        tx(() -> entityManager.persist(setting));
    }

    private long registerTogether(User first, String firstCode, User second, String secondCode) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var results = List.of(
                    executor.submit(() -> attempt(barrier, first, firstCode)),
                    executor.submit(() -> attempt(barrier, second, secondCode)));
            long succeeded = 0;
            for (var result : results) {
                if (result.get(10, TimeUnit.SECONDS)) {
                    succeeded++;
                }
            }
            return succeeded;
        }
    }

    private boolean attempt(CyclicBarrier barrier, User registrant, String code) throws Exception {
        barrier.await(5, TimeUnit.SECONDS);
        try {
            register(registrant, code);
            return true;
        } catch (CustomException e) {
            return false;
        }
    }

    private void register(User registrant, String code) {
        tx(() -> registrationUseCase.registerAtSignup(registrant.getId(), code));
    }

    private User save(User user) {
        tx(() -> entityManager.persist(user));
        return user;
    }

    private void savePersonalCode(String code, User owner) {
        tx(() -> entityManager.persist(RewardCode.personal(new RewardCodeText(code), owner.getId())));
    }

    private void saveSetting(int version, boolean enabled) {
        tx(() -> entityManager.persist(ReferralRewardSetting.builder().versionNumber(version).enabled(enabled)
                .registrationInviterPolicyId(policy.policyId()).build()));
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
