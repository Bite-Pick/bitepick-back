package com.magambell.server.coupon.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.EXPIRES_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static com.magambell.server.coupon.domain.CouponTestFixture.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.common.exception.DuplicateException;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.coupon.adapter.out.persistence.CouponPolicyCommandAdapter;
import com.magambell.server.coupon.adapter.out.persistence.CouponPolicyQueryAdapter;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponCommandAdapter;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponQueryAdapter;
import com.magambell.server.coupon.app.port.in.CouponIssueUseCase;
import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.app.port.in.dto.IssuedCouponDTO;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.app.port.in.request.IssueCouponServiceRequest;
import com.magambell.server.coupon.domain.entity.CouponPolicyTerms;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.CouponValidityType;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.coupon.domain.repository.CouponPolicyRepository;
import com.magambell.server.coupon.domain.repository.CouponPolicyVersionRepository;
import com.magambell.server.coupon.domain.repository.MemberCouponRepository;
import com.magambell.server.user.adapter.out.persistence.UserQueryAdapter;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
@Import({QuerydslConfig.class, JpaAuditingConfig.class, CouponPolicyService.class, CouponIssueService.class,
        CouponPolicyQueryAdapter.class, CouponPolicyCommandAdapter.class,
        MemberCouponQueryAdapter.class, MemberCouponCommandAdapter.class, UserQueryAdapter.class})
class CouponServiceIntegrationTest {

    @Autowired private CouponPolicyUseCase policyUseCase;
    @Autowired private CouponIssueUseCase issueUseCase;
    @Autowired private MemberCouponRepository memberCouponRepository;
    @Autowired private CouponPolicyRepository policyRepository;
    @Autowired private CouponPolicyVersionRepository versionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockBean(name = "couponClock") private Clock clock;

    private boolean committedFixtures;

    @BeforeEach
    void setUp() {
        setTime(ISSUED_AT);
    }

    @AfterEach
    void cleanCommittedFixtures() {
        if (committedFixtures) {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                entityManager.createQuery("delete from CouponHistory").executeUpdate();
                memberCouponRepository.deleteAllInBatch();
                versionRepository.deleteAllInBatch();
                policyRepository.deleteAllInBatch();
                userRepository.deleteAllInBatch();
            });
        }
    }

    @Test
    @DisplayName("정책 생성·버전 변경·발급 중단 후에도 과거 발급 조건을 보존한다")
    void managesPolicyVersionsAndPreservesIssuedTerms() {
        Long userId = userRepository.save(customer("first")).getId();
        CouponPolicyDTO first = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);
        IssuedCouponDTO issued = issue(userId, first.policyId(), "first");
        CouponPolicyDTO second = policyUseCase.revisePolicy(first.policyId(), terms().discountValue(500).build());
        policyUseCase.changeIssuanceStatus(first.policyId(), false);
        entityManager.flush();
        entityManager.clear();

        assertThat(policyUseCase.getPolicy(first.policyId()).versionNumber()).isEqualTo(2);
        assertThat(policyUseCase.getPolicyVersion(first.policyId(), 1).terms().getDiscountValue()).isEqualTo(1000);
        assertThat(second.policyVersionId()).isNotEqualTo(first.policyVersionId());
        MemberCoupon coupon = memberCouponRepository.findById(issued.memberCouponId()).orElseThrow();
        assertThat(coupon.getPolicyVersion().getId()).isEqualTo(first.policyVersionId());
        assertThat(coupon.getPolicyVersion().getTerms().getDiscountValue()).isEqualTo(1000);
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
        assertThat(coupon.getHistories()).hasSize(1);
    }

    @Test
    @DisplayName("신규 발급은 최신 정책을 사용하고 기존 요청 재시도는 원래 결과를 반환한다")
    void retriesDoNotReissueAfterPolicyRevisionOrStop() {
        Long firstUser = userRepository.save(customer("first")).getId();
        Long secondUser = userRepository.save(customer("second")).getId();
        CouponPolicyDTO first = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);
        IssuedCouponDTO original = issue(firstUser, first.policyId(), "request");
        CouponPolicyDTO revised = policyUseCase.revisePolicy(first.policyId(), terms().discountValue(500).build());
        assertThat(issue(secondUser, first.policyId(), "request").policyVersionId()).isEqualTo(revised.policyVersionId());
        policyUseCase.changeIssuanceStatus(first.policyId(), false);
        setTime(EXPIRES_AT.plusDays(1));

        assertThat(issue(firstUser, first.policyId(), "request")).isEqualTo(original);
        assertThat(memberCouponRepository.count()).isEqualTo(2);
        assertThat(historyCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("신규 발급 중단·재개는 새 버전을 만들지 않는다")
    void resumesIssuanceWithoutNewVersion() {
        Long userId = userRepository.save(customer("customer")).getId();
        CouponPolicyDTO policy = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);
        policyUseCase.changeIssuanceStatus(policy.policyId(), false);
        policyUseCase.changeIssuanceStatus(policy.policyId(), true);

        assertThat(issue(userId, policy.policyId(), "request").policyVersionId()).isEqualTo(policy.policyVersionId());
        assertThat(versionRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("발급 중단 상태에서는 새 요청을 거부한다")
    void rejectsDisabledPolicy() {
        Long userId = userRepository.save(customer("customer")).getId();
        CouponPolicyDTO policy = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);
        policyUseCase.changeIssuanceStatus(policy.policyId(), false);
        assertThatThrownBy(() -> issue(userId, policy.policyId(), "request"))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode").isEqualTo("COUPON_ISSUANCE_DISABLED");
        assertThat(memberCouponRepository.count()).isZero();
    }

    @Test
    @DisplayName("일반 정책은 버전이 달라도 다른 요청으로 다시 지급하지 않는다")
    void rejectsSecondIssueOfSinglePolicy() {
        Long userId = userRepository.save(customer("customer")).getId();
        CouponPolicyDTO policy = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);
        issue(userId, policy.policyId(), "first");
        policyUseCase.revisePolicy(policy.policyId(), terms().build());

        assertThatThrownBy(() -> issue(userId, policy.policyId(), "second"))
                .isInstanceOf(DuplicateException.class).extracting("errorCode").isEqualTo("COUPON_ALREADY_ISSUED");
        assertThat(memberCouponRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("반복 보상은 서로 다른 요청만 추가 지급한다")
    void supportsRepeatableRewards() {
        Long userId = userRepository.save(customer("customer")).getId();
        CouponPolicyDTO policy = createPolicy(CouponIssuanceMode.REPEATABLE);
        IssuedCouponDTO first = issue(userId, policy.policyId(), "first");
        IssuedCouponDTO second = issue(userId, policy.policyId(), "second");

        assertThat(first.memberCouponId()).isNotEqualTo(second.memberCouponId());
        assertThat(issue(userId, policy.policyId(), "first")).isEqualTo(first);
        assertThat(memberCouponRepository.count()).isEqualTo(2);
        assertThat(historyCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("동일 지급 요청 키를 다른 정책에 재사용하면 충돌로 처리한다")
    void rejectsRequestKeyReuseForDifferentPolicy() {
        Long userId = userRepository.save(customer("customer")).getId();
        CouponPolicyDTO first = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);
        CouponPolicyDTO second = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);
        issue(userId, first.policyId(), "request");

        assertThatThrownBy(() -> issue(userId, second.policyId(), "request"))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode")
                .isEqualTo("COUPON_ISSUE_REQUEST_CONFLICT");
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"OWNER", "ADMIN"})
    @DisplayName("사장님·관리자 계정의 발급 요청을 거부한다")
    void rejectsNonCustomer(UserRole role) {
        Long userId = userRepository.save(user("not-customer", role)).getId();
        CouponPolicyDTO policy = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);

        assertThatThrownBy(() -> issue(userId, policy.policyId(), "request"))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode").isEqualTo("COUPON_CUSTOMER_ONLY");
    }

    @Test
    @DisplayName("탈퇴한 고객에게 발급하지 않는다")
    void rejectsWithdrawnCustomer() {
        User user = userRepository.save(customer("withdrawn"));
        user.withdraw();
        CouponPolicyDTO policy = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);

        assertThatThrownBy(() -> issue(user.getId(), policy.policyId(), "request"))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode").isEqualTo("COUPON_CUSTOMER_ONLY");
    }

    @Test
    @DisplayName("발급 기간 전의 요청을 거부한다")
    void rejectsBeforeIssuanceStart() {
        Long userId = userRepository.save(customer("customer")).getId();
        CouponPolicyDTO policy = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);
        setTime(ISSUED_AT.minusDays(1).minusNanos(1));
        assertThatThrownBy(() -> issue(userId, policy.policyId(), "request"))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode")
                .isEqualTo("COUPON_OUTSIDE_ISSUANCE_PERIOD");
    }

    @Test
    @DisplayName("발급 기간의 종료 시각부터 요청을 거부한다")
    void rejectsAtIssuanceEnd() {
        Long userId = userRepository.save(customer("customer")).getId();
        CouponPolicyDTO policy = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);
        setTime(ISSUED_AT.plusDays(1));
        assertThatThrownBy(() -> issue(userId, policy.policyId(), "request"))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode")
                .isEqualTo("COUPON_OUTSIDE_ISSUANCE_PERIOD");
    }

    @Test
    @DisplayName("만료일이 지난 정책은 신규 발급하지 않는다")
    void rejectsExpiredFixedDate() {
        Long userId = userRepository.save(customer("customer")).getId();
        CouponPolicyDTO policy = policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(
                CouponIssuanceMode.SINGLE_PER_MEMBER, terms().issuanceEndsAt(null).build()));
        setTime(EXPIRES_AT);

        assertThatThrownBy(() -> issue(userId, policy.policyId(), "request"))
                .isInstanceOf(InvalidRequestException.class).extracting("errorCode").isEqualTo("COUPON_ALREADY_EXPIRED");
    }

    @Test
    @DisplayName("발급일 미포함 상대 기한으로 쿠폰 만료 시각을 저장한다")
    void issuesRelativeExpiryCoupon() {
        Long userId = userRepository.save(customer("customer")).getId();
        CouponPolicyTerms relative = terms().validityType(CouponValidityType.DAYS_AFTER_ISSUE)
                .fixedExpiryDate(null).validityDays(3).build();
        CouponPolicyDTO policy = policyUseCase.createPolicy(
                new CreateCouponPolicyServiceRequest(CouponIssuanceMode.SINGLE_PER_MEMBER, relative));

        assertThat(issue(userId, policy.policyId(), "request").expiresAt()).isEqualTo(EXPIRES_AT.plusDays(1));
    }

    @Test
    @DisplayName("없는 정책·회원·버전을 구분해 오류를 반환한다")
    void reportsMissingResources() {
        CouponPolicyDTO policy = createPolicy(CouponIssuanceMode.SINGLE_PER_MEMBER);
        assertThatThrownBy(() -> issue(1L, Long.MAX_VALUE, "request"))
                .isInstanceOf(NotFoundException.class).extracting("errorCode").isEqualTo("COUPON_POLICY_NOT_FOUND");
        assertThatThrownBy(() -> issue(Long.MAX_VALUE, policy.policyId(), "request"))
                .isInstanceOf(NotFoundException.class).extracting("errorCode").isEqualTo("USER_NOT_FOUND");
        assertThatThrownBy(() -> policyUseCase.getPolicyVersion(policy.policyId(), 100))
                .isInstanceOf(NotFoundException.class).extracting("errorCode").isEqualTo("COUPON_POLICY_VERSION_NOT_FOUND");
    }

    @Test
    @DisplayName("정책 생성·수정의 잘못된 입력은 저장하지 않는다")
    void rejectsInvalidPolicyRequests() {
        assertThatThrownBy(() -> policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(
                CouponIssuanceMode.SINGLE_PER_MEMBER, null))).isInstanceOf(InvalidRequestException.class);
        assertThat(policyRepository.count()).isZero();
        assertThat(versionRepository.count()).isZero();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("상위 거래가 롤백되면 보유 쿠폰과 발급 이력도 함께 롤백된다")
    void rollsBackCouponAndHistoryWithCaller() {
        Fixture fixture = committedFixture(CouponIssuanceMode.SINGLE_PER_MEMBER);
        assertThatThrownBy(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            issue(fixture.userId(), fixture.policyId(), "request");
            throw new IllegalStateException("호출한 거래 실패");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(memberCouponRepository.count()).isZero();
        Long histories = new TransactionTemplate(transactionManager).execute(status -> historyCount());
        assertThat(histories).isZero();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("동시에 같은 지급 요청이 들어와도 쿠폰과 이력을 한 건만 생성한다")
    void concurrentRetriesIssueOnce() throws Exception {
        Fixture fixture = committedFixture(CouponIssuanceMode.REPEATABLE);
        List<IssuedCouponDTO> results = concurrently(List.of(
                () -> issue(fixture.userId(), fixture.policyId(), "same-request"),
                () -> issue(fixture.userId(), fixture.policyId(), "same-request"),
                () -> issue(fixture.userId(), fixture.policyId(), "same-request")
        ));

        assertThat(results).extracting(IssuedCouponDTO::memberCouponId).containsOnly(results.getFirst().memberCouponId());
        assertThat(memberCouponRepository.count()).isEqualTo(1);
        Long histories = new TransactionTemplate(transactionManager).execute(status -> historyCount());
        assertThat(histories).isEqualTo(1L);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("일반 정책의 서로 다른 동시 요청은 한 건만 발급하고 나머지는 중복으로 거부한다")
    void concurrentDifferentRequestsRespectSinglePolicy() throws Exception {
        Fixture fixture = committedFixture(CouponIssuanceMode.SINGLE_PER_MEMBER);
        List<Object> results = concurrently(List.of(
                () -> attemptIssue(fixture, "first"),
                () -> attemptIssue(fixture, "second")
        ));

        assertThat(results.stream().filter(IssuedCouponDTO.class::isInstance)).hasSize(1);
        assertThat(results).contains("COUPON_ALREADY_ISSUED");
        assertThat(memberCouponRepository.count()).isEqualTo(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("서로 다른 수신자에게 같은 보상 이벤트를 동시에 지급할 수 있다")
    void concurrentlyIssuesToDifferentRecipients() throws Exception {
        Fixture fixture = committedFixture(CouponIssuanceMode.SINGLE_PER_MEMBER);
        Long secondUserId = new TransactionTemplate(transactionManager).execute(
                status -> userRepository.save(customer("second-recipient")).getId());
        List<IssuedCouponDTO> results = concurrently(List.of(
                () -> issue(fixture.userId(), fixture.policyId(), "same-event"),
                () -> issue(secondUserId, fixture.policyId(), "same-event")
        ));

        assertThat(results).extracting(IssuedCouponDTO::memberCouponId).doesNotHaveDuplicates();
        assertThat(memberCouponRepository.count()).isEqualTo(2);
        Long histories = new TransactionTemplate(transactionManager).execute(status -> historyCount());
        assertThat(histories).isEqualTo(2L);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("동시 정책 수정은 서로 다른 버전 번호로 저장한다")
    void concurrentRevisionsCreateDistinctVersions() throws Exception {
        Fixture fixture = committedFixture(CouponIssuanceMode.SINGLE_PER_MEMBER);
        List<CouponPolicyDTO> results = concurrently(List.of(
                () -> policyUseCase.revisePolicy(fixture.policyId(), terms().discountValue(500).build()),
                () -> policyUseCase.revisePolicy(fixture.policyId(), terms().discountValue(700).build())
        ));

        assertThat(results).extracting(CouponPolicyDTO::versionNumber).containsExactlyInAnyOrder(2, 3);
        assertThat(policyUseCase.getPolicy(fixture.policyId()).versionNumber()).isEqualTo(3);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("상위 거래에서 정책을 먼저 조회했어도 다른 거래가 확정한 최신 버전으로 발급한다")
    void refreshesPolicyPreviouslyLoadedByCaller() {
        Fixture fixture = committedFixture(CouponIssuanceMode.SINGLE_PER_MEMBER);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var previouslyLoaded = policyRepository.findById(fixture.policyId()).orElseThrow();
            assertThat(previouslyLoaded.getLatestVersionNumber()).isEqualTo(1);
            var executor = Executors.newSingleThreadExecutor();
            try {
                CouponPolicyDTO revised = executor.submit(() -> policyUseCase.revisePolicy(
                        fixture.policyId(), terms().discountValue(500).build())).get(15, TimeUnit.SECONDS);
                assertThat(issue(fixture.userId(), fixture.policyId(), "request").policyVersionId())
                        .isEqualTo(revised.policyVersionId());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            } finally {
                executor.shutdownNow();
            }
        });
    }

    private CouponPolicyDTO createPolicy(CouponIssuanceMode mode) {
        return policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(mode, terms().build()));
    }

    private IssuedCouponDTO issue(Long userId, Long policyId, String key) {
        return issueUseCase.issueCoupon(new IssueCouponServiceRequest(userId, policyId, CouponIssueSource.MANUAL, key));
    }

    private Object attemptIssue(Fixture fixture, String request) {
        try {
            return issue(fixture.userId(), fixture.policyId(), request);
        } catch (DuplicateException e) {
            return e.getErrorCode();
        }
    }

    private long historyCount() {
        return entityManager.createQuery("select count(h) from CouponHistory h", Long.class).getSingleResult();
    }

    private Fixture committedFixture(CouponIssuanceMode mode) {
        committedFixtures = true;
        return new TransactionTemplate(transactionManager).execute(status -> new Fixture(
                userRepository.save(customer("committed")).getId(), createPolicy(mode).policyId()));
    }

    private void setTime(LocalDateTime now) {
        when(clock.instant()).thenReturn(now.toInstant(ZoneOffset.UTC));
    }

    private <T> List<T> concurrently(List<Callable<T>> tasks) throws Exception {
        var executor = Executors.newFixedThreadPool(tasks.size());
        var ready = new CountDownLatch(tasks.size());
        var start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("동시 요청 시작 시간 초과");
                    }
                    return task.call();
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(15, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private record Fixture(Long userId, Long policyId) {
    }
}
