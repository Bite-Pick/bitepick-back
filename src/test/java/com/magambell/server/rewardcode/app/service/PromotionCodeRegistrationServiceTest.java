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
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.rewardcode.adapter.out.persistence.CodeRegistrationCommandAdapter;
import com.magambell.server.rewardcode.adapter.out.persistence.CodeRegistrationQueryAdapter;
import com.magambell.server.rewardcode.adapter.out.persistence.RewardCodeCommandAdapter;
import com.magambell.server.rewardcode.adapter.out.persistence.RewardCodeQueryAdapter;
import com.magambell.server.rewardcode.app.port.in.PromotionCodeRegistrationUseCase;
import com.magambell.server.rewardcode.app.port.in.dto.CodeRegistrationDTO;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.entity.RewardGrant;
import com.magambell.server.rewardcode.domain.enums.RewardGrantStatus;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import com.magambell.server.user.adapter.out.persistence.UserQueryAdapter;
import com.magambell.server.user.domain.enums.UserRole;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
@Import({QuerydslConfig.class, JpaAuditingConfig.class, PromotionCodeRegistrationService.class,
        RewardCodeQueryAdapter.class, RewardCodeCommandAdapter.class, CodeRegistrationQueryAdapter.class,
        CodeRegistrationCommandAdapter.class, UserQueryAdapter.class, CouponPolicyService.class, CouponRewardService.class,
        CouponPolicyQueryAdapter.class, CouponPolicyCommandAdapter.class, CouponOrderQueryAdapter.class,
        CouponReservationQueryAdapter.class,
        MemberCouponQueryAdapter.class, MemberCouponCommandAdapter.class})
class PromotionCodeRegistrationServiceTest {

    @Autowired private PromotionCodeRegistrationUseCase registrationUseCase;
    @Autowired private CouponPolicyUseCase policyUseCase;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockBean(name = "couponClock") private Clock clock;

    private CouponPolicyDTO policy;
    private Long userId;

    @BeforeEach
    void setUp() {
        setTime(ISSUED_AT);
        policy = createPolicy(CouponIssuanceMode.REPEATABLE);
        userId = saveCustomer("customer");
    }

    @AfterEach
    void cleanCommittedFixtures() {
        tx(() -> List.of("RewardGrant", "CodeRegistration", "RewardCode", "CouponHistory", "MemberCoupon",
                        "CouponPolicyVersion", "CouponPolicy", "User")
                .forEach(name -> entityManager.createQuery("delete from " + name).executeUpdate()));
    }

    @Test
    @DisplayName("코드를 등록하면 쿠폰·등록 이력·지급 이력·발급 수량을 함께 저장한다")
    void registersAndIssuesCoupon() {
        saveCode("WELCOME", policy, 10);

        CodeRegistrationDTO result = registrationUseCase.register(userId, " welcome ");

        assertThat(result.newlyRegistered()).isTrue();
        assertThat(result.code()).isEqualTo("WELCOME");
        assertThat(result.registeredAt()).isEqualTo(ISSUED_AT);
        assertThat(entityManager.createQuery("from RewardGrant", RewardGrant.class).getSingleResult()).satisfies(grant -> {
            assertThat(grant.getStatus()).isEqualTo(RewardGrantStatus.ISSUED);
            assertThat(grant.getRecipientId()).isEqualTo(userId);
            assertThat(grant.getMemberCouponId()).isEqualTo(result.coupon().memberCouponId());
            assertThat(grant.getCouponPolicyVersionNumber()).isEqualTo(policy.versionNumber());
        });
        assertThat(issuedCount("WELCOME")).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 코드를 다시 등록하면 코드가 중단된 뒤에도 기존 결과를 반환하고 수량을 늘리지 않는다")
    void returnsPreviousResult() {
        saveCode("WELCOME", policy, 1);
        CodeRegistrationDTO first = registrationUseCase.register(userId, "WELCOME");
        tx(() -> findCode("WELCOME").deactivate());

        CodeRegistrationDTO retried = registrationUseCase.register(userId, "WELCOME");

        assertThat(retried.newlyRegistered()).isFalse();
        assertThat(retried.registrationId()).isEqualTo(first.registrationId());
        assertThat(retried.coupon()).isEqualTo(first.coupon());
        assertThat(issuedCount("WELCOME")).isEqualTo(1);
        assertThat(count("MemberCoupon")).isEqualTo(1);
    }

    @Test
    @DisplayName("다른 코드로 같은 정책의 쿠폰을 추가로 받을 수 있고 한도는 코드마다 따로 계산한다")
    void issuesSamePolicyThroughDifferentCodes() {
        saveCode("FIRST", policy, 1);
        saveCode("SECOND", policy, 1);

        registrationUseCase.register(userId, "FIRST");
        registrationUseCase.register(userId, "SECOND");

        assertThat(count("MemberCoupon")).isEqualTo(2);
        assertThat(issuedCount("FIRST")).isEqualTo(1);
        assertThat(issuedCount("SECOND")).isEqualTo(1);
        assertRejected(() -> registrationUseCase.register(saveCustomer("late"), "FIRST"), ErrorCode.REWARD_CODE_LIMIT_REACHED);
    }

    @Test
    @DisplayName("한도를 설정하지 않은 코드는 계속 지급하면서 수량을 기록한다")
    void issuesWithoutLimit() {
        saveCode("UNLIMITED", policy, null);
        for (int i = 0; i < 3; i++) {
            registrationUseCase.register(saveCustomer("customer" + i), "UNLIMITED");
        }
        assertThat(issuedCount("UNLIMITED")).isEqualTo(3);
    }

    @Test
    @DisplayName("쿠폰을 지급할 수 없으면 등록 이력과 발급 수량도 남기지 않는다")
    void rollsBackWhenCouponCannotBeIssued() {
        saveCode("SINGLE", createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER), 10);
        saveCode("STOPPED", policy, 10);
        policyUseCase.changeIssuanceStatus(policy.policyId(), false);

        assertRejected(() -> registrationUseCase.register(userId, "SINGLE"), ErrorCode.REWARD_COUPON_POLICY_NOT_REPEATABLE);
        assertRejected(() -> registrationUseCase.register(userId, "STOPPED"), ErrorCode.COUPON_ISSUANCE_DISABLED);

        assertThat(count("CodeRegistration")).isZero();
        assertThat(count("MemberCoupon")).isZero();
        assertThat(issuedCount("SINGLE")).isZero();
        assertThat(issuedCount("STOPPED")).isZero();
    }

    @Test
    @DisplayName("없는 코드, 기간 외 코드, 친구 추천코드, 고객이 아닌 회원의 등록을 거부한다")
    void rejectsInvalidRegistration() {
        Long ownerId = saveUser("owner", UserRole.OWNER);
        saveCode("WELCOME", policy, null);
        tx(() -> {
            entityManager.persist(RewardCode.personal(new RewardCodeText("AAAA2222"), userId));
            entityManager.persist(RewardCode.promotion(new RewardCodeText("ENDED"), policy.policyId(), null, ISSUED_AT, null));
        });

        assertRejected(() -> registrationUseCase.register(userId, "UNKNOWN"), ErrorCode.REWARD_CODE_NOT_FOUND);
        assertRejected(() -> registrationUseCase.register(userId, "ENDED"), ErrorCode.REWARD_CODE_OUTSIDE_PERIOD);
        assertRejected(() -> registrationUseCase.register(userId, "AAAA2222"), ErrorCode.REFERRAL_SIGNUP_ONLY);
        assertRejected(() -> registrationUseCase.register(ownerId, "WELCOME"), ErrorCode.REWARD_CODE_CUSTOMER_ONLY);
        assertThat(count("CodeRegistration")).isZero();
    }

    @RepeatedTest(3)
    @DisplayName("남은 수량보다 많은 회원이 동시에 등록해도 한도만큼만 지급한다")
    void keepsLimitForConcurrentCustomers() throws Exception {
        saveCode("LIMITED", policy, 2);
        List<Long> userIds = List.of(userId, saveCustomer("second"), saveCustomer("third"), saveCustomer("fourth"));

        assertThat(registerTogether(userIds, "LIMITED")).filteredOn(Optional::isPresent).hasSize(2);

        assertThat(issuedCount("LIMITED")).isEqualTo(2);
        assertThat(count("MemberCoupon")).isEqualTo(2);
        assertThat(count("CodeRegistration")).isEqualTo(2);
    }

    @RepeatedTest(3)
    @DisplayName("같은 회원이 같은 코드를 동시에 등록하면 한 번만 지급하고 두 요청에 같은 결과를 반환한다")
    void issuesOnceForConcurrentRetries() throws Exception {
        saveCode("WELCOME", policy, 10);

        var results = registerTogether(List.of(userId, userId), "WELCOME").stream().map(Optional::orElseThrow).toList();

        assertThat(results).extracting(CodeRegistrationDTO::newlyRegistered).containsExactlyInAnyOrder(true, false);
        assertThat(results.get(0).registrationId()).isEqualTo(results.get(1).registrationId());
        assertThat(results.get(0).coupon()).isEqualTo(results.get(1).coupon());
        assertThat(issuedCount("WELCOME")).isEqualTo(1);
        assertThat(count("MemberCoupon")).isEqualTo(1);
    }

    private List<Optional<CodeRegistrationDTO>> registerTogether(List<Long> userIds, String code) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(userIds.size());
        try (var executor = Executors.newFixedThreadPool(userIds.size())) {
            List<Future<Optional<CodeRegistrationDTO>>> futures = new ArrayList<>();
            for (Long id : userIds) {
                futures.add(executor.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    try {
                        return Optional.of(registrationUseCase.register(id, code));
                    } catch (CustomException e) {
                        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REWARD_CODE_LIMIT_REACHED.name());
                        return Optional.empty();
                    }
                }));
            }
            List<Optional<CodeRegistrationDTO>> results = new ArrayList<>();
            for (var future : futures) {
                results.add(future.get(10, TimeUnit.SECONDS));
            }
            return results;
        }
    }

    private void saveCode(String code, CouponPolicyDTO linkedPolicy, Integer limit) {
        tx(() -> entityManager.persist(RewardCode.promotion(new RewardCodeText(code), linkedPolicy.policyId(),
                null, null, limit)));
    }

    private RewardCode findCode(String code) {
        return entityManager.createQuery("from RewardCode where code = :code", RewardCode.class)
                .setParameter("code", code).getSingleResult();
    }

    private int issuedCount(String code) {
        return findCode(code).getIssuedCount();
    }

    private long count(String entity) {
        return entityManager.createQuery("select count(e) from " + entity + " e", Long.class).getSingleResult();
    }

    private CouponPolicyDTO createPolicy(CouponIssuanceMode mode) {
        return policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(mode, terms().build()));
    }

    private Long saveCustomer(String name) {
        return saveUser(name, UserRole.CUSTOMER);
    }

    private Long saveUser(String name, UserRole role) {
        var user = role == UserRole.CUSTOMER ? customer(name) : user(name, role);
        tx(() -> entityManager.persist(user));
        return user.getId();
    }

    private void setTime(LocalDateTime time) {
        when(clock.instant()).thenReturn(time.toInstant(ZoneOffset.UTC));
    }

    private void tx(Runnable action) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> action.run());
    }

    private void assertRejected(ThrowingCallable action, ErrorCode expected) {
        assertThatThrownBy(action).isInstanceOf(CustomException.class)
                .extracting("errorCode").isEqualTo(expected.name());
    }
}
