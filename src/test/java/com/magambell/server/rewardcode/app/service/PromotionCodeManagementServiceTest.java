package com.magambell.server.rewardcode.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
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
import com.magambell.server.coupon.app.port.out.MemberCouponCommandPort;
import com.magambell.server.coupon.app.service.CouponPolicyService;
import com.magambell.server.coupon.app.service.CouponRewardService;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.rewardcode.adapter.out.persistence.CodeRegistrationCommandAdapter;
import com.magambell.server.rewardcode.adapter.out.persistence.CodeRegistrationQueryAdapter;
import com.magambell.server.rewardcode.adapter.out.persistence.RewardCodeCommandAdapter;
import com.magambell.server.rewardcode.adapter.out.persistence.RewardCodeQueryAdapter;
import com.magambell.server.rewardcode.app.port.in.PromotionCodeManagementUseCase;
import com.magambell.server.rewardcode.app.port.in.PromotionCodeQueryUseCase;
import com.magambell.server.rewardcode.app.port.in.PromotionCodeRegistrationUseCase;
import com.magambell.server.rewardcode.app.port.in.dto.PromotionCodeDTO;
import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeListServiceRequest;
import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeSettingServiceRequest;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import com.magambell.server.user.adapter.out.persistence.UserQueryAdapter;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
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
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({QuerydslConfig.class, JpaAuditingConfig.class, PromotionCodeManagementService.class,
        PromotionCodeQueryService.class, PromotionCodeRegistrationService.class, RewardCodeQueryAdapter.class, RewardCodeCommandAdapter.class,
        CodeRegistrationQueryAdapter.class, CodeRegistrationCommandAdapter.class, UserQueryAdapter.class,
        CouponPolicyService.class, CouponRewardService.class, CouponPolicyQueryAdapter.class,
        CouponPolicyCommandAdapter.class, CouponOrderQueryAdapter.class, CouponReservationQueryAdapter.class,
        MemberCouponQueryAdapter.class, MemberCouponCommandAdapter.class})
class PromotionCodeManagementServiceTest {

    @Autowired private PromotionCodeManagementUseCase managementUseCase;
    @Autowired private PromotionCodeQueryUseCase queryUseCase;
    @Autowired private PromotionCodeRegistrationUseCase registrationUseCase;
    @Autowired private CouponPolicyUseCase policyUseCase;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @SpyBean private MemberCouponCommandPort memberCouponCommandPort;
    @MockBean(name = "couponClock") private Clock clock;

    private Long policyId;
    private Long otherPolicyId;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(ISSUED_AT.toInstant(ZoneOffset.UTC));
        policyId = createPolicy(CouponIssuanceMode.REPEATABLE);
        otherPolicyId = createPolicy(CouponIssuanceMode.REPEATABLE);
    }

    @AfterEach
    void cleanCommittedFixtures() {
        tx(() -> List.of("RewardGrant", "CodeRegistration", "RewardCode", "CouponHistory", "MemberCoupon",
                        "CouponPolicyVersion", "CouponPolicy", "User")
                .forEach(name -> entityManager.createQuery("delete from " + name).executeUpdate()));
    }

    @Test
    @DisplayName("코드를 대문자로 저장해 활성 상태로 만들고 바로 등록할 수 있다")
    void createsCode() {
        PromotionCodeDTO code = managementUseCase.create(setting("welcome", policyId, 10));

        assertThat(code.code()).isEqualTo("WELCOME");
        assertThat(code.active()).isTrue();
        assertThat(code.couponPolicy().policyId()).isEqualTo(policyId);
        assertThat(code.remainingCount()).isEqualTo(10);
        registrationUseCase.register(saveCustomer("customer"), "WELCOME");
        assertThat(managementUseCase.changeStatus(code.rewardCodeId(), true).remainingCount()).isEqualTo(9);
    }

    @Test
    @DisplayName("개인 추천코드를 포함해 이미 있는 코드로는 만들거나 바꿀 수 없다")
    void rejectsDuplicatedCode() {
        tx(() -> entityManager.persist(RewardCode.personal(new RewardCodeText("AAAA2222"), 1L)));
        Long id = managementUseCase.create(setting("FIRST", policyId, null)).rewardCodeId();

        assertRejected(() -> managementUseCase.create(setting("aaaa2222", policyId, null)), ErrorCode.REWARD_CODE_DUPLICATED);
        assertRejected(() -> managementUseCase.changeSetting(id, setting("AAAA2222", policyId, null)),
                ErrorCode.REWARD_CODE_DUPLICATED);
        assertThat(find(id).getCode()).isEqualTo("FIRST");
    }

    @Test
    @DisplayName("보상으로 지급할 수 없는 정책은 거부하지만 발급 시작 전인 정책은 미리 연결할 수 있다")
    void validatesPolicy() {
        Long upcoming = createPolicy(ISSUED_AT.plusDays(1), ISSUED_AT.plusDays(2));
        Long ended = createPolicy(ISSUED_AT.minusDays(2), ISSUED_AT);
        Long single = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);
        Long stopped = createPolicy(CouponIssuanceMode.REPEATABLE);
        policyUseCase.changeIssuanceStatus(stopped, false);

        assertThat(managementUseCase.create(setting("UPCOMING", upcoming, null)).active()).isTrue();
        assertRejected(() -> managementUseCase.create(setting("ENDED", ended, null)), ErrorCode.COUPON_OUTSIDE_ISSUANCE_PERIOD);
        assertRejected(() -> managementUseCase.create(setting("SINGLE", single, null)),
                ErrorCode.REWARD_COUPON_POLICY_NOT_REPEATABLE);
        assertRejected(() -> managementUseCase.create(setting("STOPPED", stopped, null)), ErrorCode.COUPON_ISSUANCE_DISABLED);
        assertRejected(() -> managementUseCase.create(setting("UNKNOWN", 999L, null)), ErrorCode.COUPON_POLICY_NOT_FOUND);
        assertRejected(() -> managementUseCase.create(new PromotionCodeSettingServiceRequest("PERIOD", policyId,
                ISSUED_AT, ISSUED_AT, null)), ErrorCode.INVALID_REWARD_CODE_SETTING);
    }

    @Test
    @DisplayName("등록된 적이 없으면 코드와 정책도 바꿀 수 있고, 등록된 뒤에는 기간과 한도만 바꿀 수 있다")
    void limitsChangesAfterRegistration() {
        Long id = managementUseCase.create(setting("FIRST", policyId, 5)).rewardCodeId();
        managementUseCase.changeSetting(id, setting("SECOND", otherPolicyId, 5));
        assertRejected(() -> registrationUseCase.register(saveCustomer("early"), "FIRST"), ErrorCode.REWARD_CODE_NOT_FOUND);
        registrationUseCase.register(saveCustomer("customer1"), "SECOND");
        registrationUseCase.register(saveCustomer("customer2"), "SECOND");

        assertRejected(() -> managementUseCase.changeSetting(id, setting("THIRD", otherPolicyId, 5)),
                ErrorCode.REWARD_CODE_ALREADY_REGISTERED);
        assertRejected(() -> managementUseCase.changeSetting(id, setting("SECOND", policyId, 5)),
                ErrorCode.REWARD_CODE_ALREADY_REGISTERED);
        assertRejected(() -> managementUseCase.changeSetting(id, setting("SECOND", otherPolicyId, 1)),
                ErrorCode.REWARD_CODE_LIMIT_BELOW_ISSUED);

        // 연결된 정책의 발급이 중단된 뒤에도 기간과 한도는 조정할 수 있다.
        policyUseCase.changeIssuanceStatus(otherPolicyId, false);
        PromotionCodeDTO changed = managementUseCase.changeSetting(id, new PromotionCodeSettingServiceRequest("second",
                otherPolicyId, null, ISSUED_AT.plusDays(3), 2));
        assertThat(changed.registrationEndsAt()).isEqualTo(ISSUED_AT.plusDays(3));
        assertThat(changed.remainingCount()).isZero();
        assertThat(managementUseCase.changeSetting(id, setting("SECOND", otherPolicyId, null)).remainingCount()).isNull();
    }

    @Test
    @DisplayName("코드를 중단하면 신규 등록만 막고, 다시 활성화하면 등록할 수 있다")
    void changesStatus() {
        Long id = managementUseCase.create(setting("WELCOME", policyId, null)).rewardCodeId();
        Long registered = saveCustomer("registered");
        registrationUseCase.register(registered, "WELCOME");

        managementUseCase.changeStatus(id, false);
        assertThat(registrationUseCase.register(registered, "WELCOME").newlyRegistered()).isFalse();
        Long newcomer = saveCustomer("newcomer");
        assertRejected(() -> registrationUseCase.register(newcomer, "WELCOME"), ErrorCode.REWARD_CODE_INACTIVE);
        managementUseCase.changeStatus(id, true);
        assertThat(registrationUseCase.register(newcomer, "WELCOME").newlyRegistered()).isTrue();
    }

    @Test
    @DisplayName("개인 추천코드는 바이트픽 코드 관리 기능으로 바꿀 수 없다")
    void doesNotManagePersonalCode() {
        RewardCode personal = RewardCode.personal(new RewardCodeText("AAAA2222"), 1L);
        tx(() -> entityManager.persist(personal));

        assertRejected(() -> managementUseCase.changeStatus(personal.getId(), false), ErrorCode.REWARD_CODE_NOT_FOUND);
        assertRejected(() -> managementUseCase.changeStatus(999L, false), ErrorCode.REWARD_CODE_NOT_FOUND);
    }

    @Test
    @DisplayName("목록은 개인 추천코드를 제외하고 코드·상태·정책·등록 기간 조건을 적용한다")
    void searchesCodes() {
        tx(() -> entityManager.persist(RewardCode.personal(new RewardCodeText("SPRING22"), 1L)));
        Long january = managementUseCase.create(new PromotionCodeSettingServiceRequest("SPRING1", policyId,
                ISSUED_AT, ISSUED_AT.plusDays(10), 5)).rewardCodeId();
        Long always = managementUseCase.create(setting("SPRING2", otherPolicyId, null)).rewardCodeId();
        managementUseCase.changeStatus(always, false);
        registrationUseCase.register(saveCustomer("customer"), "SPRING1");

        assertThat(search(null, null, null, null, null)).containsExactly(always, january);
        assertThat(search("ring1", null, null, null, null)).containsExactly(january);
        assertThat(search(null, true, null, null, null)).containsExactly(january);
        assertThat(search(null, null, otherPolicyId, null, null)).containsExactly(always);
        assertThat(search(null, null, null, ISSUED_AT.plusDays(10), null)).containsExactly(always);
        assertThat(search(null, null, null, null, ISSUED_AT)).containsExactly(always);
        assertThat(search(null, null, null, ISSUED_AT.plusDays(9), ISSUED_AT.plusDays(20))).containsExactly(always, january);
        PromotionCodeDTO code = queryUseCase.searchCodes(
                new PromotionCodeListServiceRequest(2, 1, null, null, null, null, null)).getContent().getFirst();
        assertThat(code.registrantCount()).isEqualTo(1);
        assertThat(code.remainingCount()).isEqualTo(4);
        assertThat(code.couponPolicy().policyId()).isEqualTo(policyId);
    }

    @Test
    @DisplayName("등록 이력은 해당 코드의 회원과 지급 쿠폰을 최신순으로 보여주고 만료된 쿠폰은 만료로 표시한다")
    void getsRegistrations() {
        Long id = managementUseCase.create(setting("WELCOME", policyId, 5)).rewardCodeId();
        managementUseCase.create(setting("OTHER", policyId, 5));
        Long first = saveCustomer("first");
        Long second = saveCustomer("second");
        var firstCoupon = registrationUseCase.register(first, "WELCOME").coupon();
        registrationUseCase.register(first, "OTHER");
        when(clock.instant()).thenReturn(ISSUED_AT.plusHours(1).toInstant(ZoneOffset.UTC));
        registrationUseCase.register(second, "WELCOME");

        var page = queryUseCase.getRegistrations(id, 1, 20);
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).extracting("userId").containsExactly(second, first);
        assertThat(page.getContent().get(1)).satisfies(registration -> {
            assertThat(registration.name()).isEqualTo("first");
            assertThat(registration.email()).isEqualTo("first@example.com");
            assertThat(registration.registeredAt()).isEqualTo(ISSUED_AT);
            assertThat(registration.memberCouponId()).isEqualTo(firstCoupon.memberCouponId());
            assertThat(registration.couponTitle()).isEqualTo("신규 고객 할인");
            assertThat(registration.couponStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
        });
        when(clock.instant()).thenReturn(ISSUED_AT.plusDays(5).toInstant(ZoneOffset.UTC));
        assertThat(queryUseCase.getRegistrations(id, 2, 1).getContent()).extracting("couponStatus")
                .containsExactly(MemberCouponStatus.EXPIRED);
        assertRejected(() -> queryUseCase.getRegistrations(999L, 1, 20), ErrorCode.REWARD_CODE_NOT_FOUND);
    }

    @Test
    @DisplayName("쿠폰을 발급하는 사이 관리자가 정책을 바꾸면 이전 정책의 쿠폰을 남기지 않고 등록을 거부한다")
    void rejectsRegistrationWhenPolicyChangesDuringIssue() {
        Long id = managementUseCase.create(setting("WELCOME", policyId, null)).rewardCodeId();
        changeDuringNextIssue(() -> managementUseCase.changeSetting(id, setting("WELCOME", otherPolicyId, null)));

        assertRejected(() -> registrationUseCase.register(saveCustomer("customer"), "WELCOME"), ErrorCode.REWARD_CODE_CHANGED);

        assertThat(count("MemberCoupon")).isZero();
        assertThat(count("CodeRegistration")).isZero();
        assertThat(find(id).getIssuedCount()).isZero();
    }

    @Test
    @DisplayName("쿠폰을 발급하는 사이 관리자가 코드를 중단하면 등록을 거부한다")
    void rejectsRegistrationWhenStoppedDuringIssue() {
        Long id = managementUseCase.create(setting("WELCOME", policyId, null)).rewardCodeId();
        changeDuringNextIssue(() -> managementUseCase.changeStatus(id, false));

        assertRejected(() -> registrationUseCase.register(saveCustomer("customer"), "WELCOME"), ErrorCode.REWARD_CODE_INACTIVE);
        assertThat(count("MemberCoupon")).isZero();
    }

    @RepeatedTest(3)
    @DisplayName("한도 변경과 등록이 동시에 실행돼도 발급 수량을 잃거나 한도를 넘지 않는다")
    void keepsCountWhileLimitChanges() throws Exception {
        Long id = managementUseCase.create(setting("WELCOME", policyId, 100)).rewardCodeId();
        List<Long> customers = List.of(saveCustomer("c1"), saveCustomer("c2"), saveCustomer("c3"), saveCustomer("c4"));
        CyclicBarrier barrier = new CyclicBarrier(customers.size() + 1);
        int success = 0;
        try (var executor = Executors.newFixedThreadPool(customers.size() + 1)) {
            List<Future<Boolean>> registrations = new ArrayList<>();
            for (Long customer : customers) {
                registrations.add(executor.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    return succeeds(() -> registrationUseCase.register(customer, "WELCOME"), ErrorCode.REWARD_CODE_LIMIT_REACHED);
                }));
            }
            Future<Boolean> change = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return succeeds(() -> managementUseCase.changeSetting(id, setting("WELCOME", policyId, 2)),
                        ErrorCode.REWARD_CODE_LIMIT_BELOW_ISSUED);
            });
            for (var registration : registrations) {
                success += registration.get(10, TimeUnit.SECONDS) ? 1 : 0;
            }
            assertThat(find(id).getIssuanceLimit()).isEqualTo(change.get(10, TimeUnit.SECONDS) ? 2 : 100);
        }

        RewardCode code = find(id);
        assertThat(code.getIssuedCount()).isEqualTo(success).isLessThanOrEqualTo(code.getIssuanceLimit());
        assertThat(count("CodeRegistration")).isEqualTo(success);
        assertThat(count("MemberCoupon")).isEqualTo(success);
    }

    private List<Long> search(String keyword, Boolean active, Long couponPolicyId, LocalDateTime from, LocalDateTime to) {
        return queryUseCase.searchCodes(new PromotionCodeListServiceRequest(1, 20, keyword, active, couponPolicyId, from, to))
                .map(PromotionCodeDTO::rewardCodeId).getContent();
    }

    /** 다음 쿠폰 저장 직전에 다른 트랜잭션에서 관리자의 변경을 완료한다. */
    private void changeDuringNextIssue(Runnable change) {
        doAnswer(invocation -> {
            CompletableFuture.runAsync(change).get(5, TimeUnit.SECONDS);
            return invocation.callRealMethod();
        }).when(memberCouponCommandPort).save(any());
    }

    private boolean succeeds(Runnable action, ErrorCode allowed) {
        try {
            action.run();
            return true;
        } catch (CustomException e) {
            assertThat(e.getErrorCode()).isEqualTo(allowed.name());
            return false;
        }
    }

    private PromotionCodeSettingServiceRequest setting(String code, Long couponPolicyId, Integer limit) {
        return new PromotionCodeSettingServiceRequest(code, couponPolicyId, null, null, limit);
    }

    private Long createPolicy(CouponIssuanceMode mode) {
        return policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(mode, terms().build())).policyId();
    }

    private Long createPolicy(LocalDateTime startsAt, LocalDateTime endsAt) {
        return policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(CouponIssuanceMode.REPEATABLE,
                terms().issuanceStartsAt(startsAt).issuanceEndsAt(endsAt).build())).policyId();
    }

    private Long saveCustomer(String name) {
        var user = customer(name);
        tx(() -> entityManager.persist(user));
        return user.getId();
    }

    private RewardCode find(Long id) {
        return entityManager.find(RewardCode.class, id);
    }

    private long count(String entity) {
        return entityManager.createQuery("select count(e) from " + entity + " e", Long.class).getSingleResult();
    }

    private void tx(Runnable action) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> action.run());
    }

    private void assertRejected(ThrowingCallable action, ErrorCode expected) {
        assertThatThrownBy(action).isInstanceOf(CustomException.class).extracting("errorCode").isEqualTo(expected.name());
    }
}
