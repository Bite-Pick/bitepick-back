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
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.common.exception.UnauthorizedException;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponCommandAdapter;
import com.magambell.server.coupon.adapter.out.persistence.MemberCouponQueryAdapter;
import com.magambell.server.coupon.app.port.in.CouponExpirationUseCase;
import com.magambell.server.coupon.app.port.in.CouponQueryUseCase;
import com.magambell.server.coupon.app.port.in.dto.MemberCouponPageDTO;
import com.magambell.server.coupon.app.port.in.request.MemberCouponListServiceRequest;
import com.magambell.server.coupon.app.port.out.MemberCouponQueryPort;
import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import com.magambell.server.coupon.domain.entity.CouponHistory;
import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponHistoryType;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.user.adapter.out.persistence.UserQueryAdapter;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

@DataJpaTest(showSql = false, properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@ActiveProfiles("test")
@Import({QuerydslConfig.class, JpaAuditingConfig.class, CouponQueryService.class, CouponExpirationService.class,
        MemberCouponQueryAdapter.class, MemberCouponCommandAdapter.class, UserQueryAdapter.class})
class CouponQueryAndExpirationIntegrationTest {

    @Autowired private EntityManager entityManager;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private CouponQueryUseCase couponQueryUseCase;
    @Autowired private CouponExpirationUseCase couponExpirationUseCase;
    @Autowired private MemberCouponQueryPort memberCouponQueryPort;
    @MockBean(name = "couponClock") private Clock clock;

    private User customer;

    @BeforeEach
    void setUp() {
        customer = customer("customer");
        entityManager.persist(customer);
        setTime(EXPIRES_AT);
    }

    @Test
    @DisplayName("다른 회원 쿠폰을 제외하고 본인 쿠폰만 조회한다")
    void returnsOnlyOwnCoupons() {
        MemberCoupon own = coupon(customer, EXPIRES_AT.plusDays(1));
        User other = customer("other");
        entityManager.persist(other);
        coupon(other, EXPIRES_AT.plusDays(1));
        flushAndClear();

        MemberCouponPageDTO result = query(null, 1, 20);
        assertThat(result.coupons()).extracting(MemberCouponDTO::memberCouponId).containsExactly(own.getId());
        assertThat(result.totalElements()).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(MemberCouponStatus.class)
    @DisplayName("배치 실행 전에도 상태와 만료 시각을 함께 적용해 필터링한다")
    void filtersEffectiveStatusBeforePaging(MemberCouponStatus status) {
        MemberCoupon available = coupon(customer, EXPIRES_AT.plusDays(1));
        MemberCoupon staleExpired = coupon(customer, EXPIRES_AT);
        MemberCoupon processedExpired = coupon(customer, EXPIRES_AT.minusDays(1));
        processedExpired.expireIfNecessary(EXPIRES_AT);
        MemberCoupon reserved = coupon(customer, EXPIRES_AT);
        ReflectionTestUtils.setField(reserved, "status", MemberCouponStatus.RESERVED);
        MemberCoupon used = coupon(customer, EXPIRES_AT);
        ReflectionTestUtils.setField(used, "status", MemberCouponStatus.USED);
        MemberCoupon revoked = coupon(customer, EXPIRES_AT);
        revoked.revoke(EXPIRES_AT.minusDays(1));
        flushAndClear();

        List<Long> expected = switch (status) {
            case AVAILABLE -> List.of(available.getId());
            case EXPIRED -> List.of(staleExpired.getId(), processedExpired.getId());
            case RESERVED -> List.of(reserved.getId());
            case USED -> List.of(used.getId());
            case REVOKED -> List.of(revoked.getId());
        };
        MemberCouponPageDTO result = query(status, 1, 1);
        assertThat(result.totalElements()).isEqualTo(expected.size());
        assertThat(result.coupons()).hasSize(1).allSatisfy(item -> {
            assertThat(item.status()).isEqualTo(status);
            assertThat(item.memberCouponId()).isIn(expected);
        });
    }

    @Test
    @DisplayName("전체 조회에서도 실제 만료 상태를 응답하지만 GET은 DB 상태·이력을 변경하지 않는다")
    void derivesExpiryWithoutMutatingOnRead() {
        MemberCoupon expired = coupon(customer, EXPIRES_AT);
        flushAndClear();

        assertThat(query(null, 1, 20).coupons()).singleElement().satisfies(item ->
                assertThat(item.status()).isEqualTo(MemberCouponStatus.EXPIRED));
        assertThat(entityManager.find(MemberCoupon.class, expired.getId()).getStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
        assertThat(historyCount(CouponHistoryType.EXPIRED)).isZero();
    }

    @Test
    @DisplayName("발급 시각이 같아도 ID 순서로 안정적으로 페이징하고 마지막·빈 페이지를 반환한다")
    void paginatesDeterministically() {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ids.add(coupon(customer, EXPIRES_AT.plusDays(1)).getId());
        }
        ids.sort(Comparator.reverseOrder());
        flushAndClear();

        MemberCouponPageDTO first = query(MemberCouponStatus.AVAILABLE, 1, 2);
        MemberCouponPageDTO second = query(MemberCouponStatus.AVAILABLE, 2, 2);
        MemberCouponPageDTO last = query(MemberCouponStatus.AVAILABLE, 3, 2);
        MemberCouponPageDTO empty = query(MemberCouponStatus.AVAILABLE, 4, 2);
        assertThat(first.coupons()).extracting(MemberCouponDTO::memberCouponId).containsExactlyElementsOf(ids.subList(0, 2));
        assertThat(second.coupons()).extracting(MemberCouponDTO::memberCouponId).containsExactlyElementsOf(ids.subList(2, 4));
        assertThat(last.coupons()).extracting(MemberCouponDTO::memberCouponId).containsExactly(ids.get(4));
        assertThat(first.totalElements()).isEqualTo(5);
        assertThat(first.totalPages()).isEqualTo(3);
        assertThat(first.hasNext()).isTrue();
        assertThat(last.hasNext()).isFalse();
        assertThat(empty.coupons()).isEmpty();
        assertThat(empty.totalElements()).isEqualTo(5);
        assertThat(empty.totalPages()).isEqualTo(3);
    }

    @Test
    @DisplayName("보유 쿠폰이 없으면 빈 목록과 페이징 정보를 반환한다")
    void returnsEmptyWallet() {
        MemberCouponPageDTO result = query(null, 1, 20);
        assertThat(result.coupons()).isEmpty();
        assertThat(result.page()).isEqualTo(1);
        assertThat(result.totalElements()).isZero();
        assertThat(result.totalPages()).isZero();
        assertThat(result.hasNext()).isFalse();
    }

    @Test
    @DisplayName("정책 변경·발급 중단 후에도 보유 쿠폰은 발급 당시 내용을 조회한다")
    void readsIssuedVersion() {
        MemberCoupon coupon = coupon(customer, EXPIRES_AT.plusDays(1));
        CouponPolicy policy = coupon.getPolicy();
        entityManager.persist(policy.createVersion(terms().title("변경된 이름").discountValue(500).build()));
        policy.stopIssuance();
        flushAndClear();

        assertThat(query(MemberCouponStatus.AVAILABLE, 1, 20).coupons()).singleElement().satisfies(item -> {
            assertThat(item.title()).isEqualTo("신규 고객 할인");
            assertThat(item.discountValue()).isEqualTo(1000);
            assertThat(item.minimumOrderAmount()).isEqualTo(5000);
        });
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"OWNER", "ADMIN"})
    @DisplayName("토큰과 별도로 DB 회원 역할을 확인해 고객 외 조회를 거부한다")
    void rejectsNonCustomerFromService(UserRole role) {
        User nonCustomer = user("non-customer", role);
        entityManager.persist(nonCustomer);
        assertThatThrownBy(() -> couponQueryUseCase.getMemberCoupons(
                new MemberCouponListServiceRequest(1, 20, null), nonCustomer.getId()))
                .isInstanceOf(UnauthorizedException.class).extracting("errorCode").isEqualTo("COUPON_CUSTOMER_NO_ACCESS");
    }

    @Test
    @DisplayName("탈퇴 회원은 쿠폰을 조회할 수 없다")
    void rejectsWithdrawnCustomer() {
        customer.withdraw();
        assertThatThrownBy(() -> query(null, 1, 20)).isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("쿠폰 여러 장의 정책 내용을 목록·개수 쿼리만으로 조회한다")
    void fetchesPolicyVersionsWithoutNPlusOne() {
        for (int i = 0; i < 5; i++) {
            coupon(customer, EXPIRES_AT.plusDays(1));
        }
        flushAndClear();
        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        var result = memberCouponQueryPort.getMemberCoupons(customer.getId(), null, EXPIRES_AT, PageRequest.of(0, 20));
        assertThat(result.getContent()).hasSize(5).allSatisfy(item -> assertThat(item.title()).isNotBlank());
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(3);
    }

    @Test
    @DisplayName("만료 배치는 사용 가능 쿠폰만 제한된 수로 처리하고 중복 만료 이력을 만들지 않는다")
    void expiresInBoundedIdempotentBatches() {
        List<Long> expiredIds = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            expiredIds.add(coupon(customer, EXPIRES_AT).getId());
        }
        MemberCoupon future = coupon(customer, EXPIRES_AT.plusDays(1));
        MemberCoupon reserved = coupon(customer, EXPIRES_AT);
        ReflectionTestUtils.setField(reserved, "status", MemberCouponStatus.RESERVED);
        MemberCoupon used = coupon(customer, EXPIRES_AT);
        ReflectionTestUtils.setField(used, "status", MemberCouponStatus.USED);
        flushAndClear();

        assertThat(couponExpirationUseCase.expireBatch(2)).isEqualTo(2);
        assertThat(couponExpirationUseCase.expireBatch(2)).isEqualTo(2);
        assertThat(couponExpirationUseCase.expireBatch(2)).isEqualTo(1);
        assertThat(couponExpirationUseCase.expireBatch(2)).isZero();
        flushAndClear();

        assertThat(historyCount(CouponHistoryType.EXPIRED)).isEqualTo(5);
        for (Long id : expiredIds) {
            MemberCoupon reloaded = entityManager.find(MemberCoupon.class, id);
            assertThat(reloaded.getStatus()).isEqualTo(MemberCouponStatus.EXPIRED);
            assertThat(reloaded.getExpiresAt()).isEqualTo(EXPIRES_AT);
            assertThat(reloaded.getHistories()).filteredOn(h -> h.getHistoryType() == CouponHistoryType.EXPIRED)
                    .singleElement().satisfies(history -> {
                        assertThat(history.getPreviousStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
                        assertThat(history.getNextStatus()).isEqualTo(MemberCouponStatus.EXPIRED);
                        assertThat(history.getOccurredAt()).isEqualTo(EXPIRES_AT);
                    });
        }
        assertThat(entityManager.find(MemberCoupon.class, future.getId()).getStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
        assertThat(entityManager.find(MemberCoupon.class, reserved.getId()).getStatus()).isEqualTo(MemberCouponStatus.RESERVED);
        assertThat(entityManager.find(MemberCoupon.class, used.getId()).getStatus()).isEqualTo(MemberCouponStatus.USED);
    }

    @Test
    @DisplayName("한국 만료일 마지막 순간에는 사용 가능하고 다음 날 자정부터 만료된다")
    void respectsMidnightBoundaryInQueryAndBatch() {
        coupon(customer, EXPIRES_AT);
        flushAndClear();
        setTime(EXPIRES_AT.minusNanos(1));
        assertThat(query(MemberCouponStatus.AVAILABLE, 1, 20).totalElements()).isEqualTo(1);
        assertThat(couponExpirationUseCase.expireBatch(10)).isZero();

        setTime(EXPIRES_AT);
        assertThat(query(MemberCouponStatus.AVAILABLE, 1, 20).totalElements()).isZero();
        assertThat(query(MemberCouponStatus.EXPIRED, 1, 20).totalElements()).isEqualTo(1);
        assertThat(couponExpirationUseCase.expireBatch(10)).isEqualTo(1);
    }

    @Test
    @DisplayName("내부 호출에서도 잘못된 조회·배치 입력은 거부한다")
    void rejectsInvalidInternalRequests() {
        assertThatThrownBy(() -> new MemberCouponListServiceRequest(0, 20, null)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> new MemberCouponListServiceRequest(1, 101, null)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> couponQueryUseCase.getMemberCoupons(null, customer.getId()))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> couponExpirationUseCase.expireBatch(0)).isInstanceOf(IllegalArgumentException.class);
    }

    private MemberCouponPageDTO query(MemberCouponStatus status, int page, int size) {
        return couponQueryUseCase.getMemberCoupons(new MemberCouponListServiceRequest(page, size, status), customer.getId());
    }

    private MemberCoupon coupon(User owner, LocalDateTime expiresAt) {
        CouponPolicy policy = CouponPolicy.create(CouponIssuanceMode.REPEATABLE);
        entityManager.persist(policy);
        var expiryDate = expiresAt.atOffset(ZoneOffset.UTC).atZoneSameInstant(ZoneId.of("Asia/Seoul"))
                .toLocalDate().minusDays(1);
        var version = policy.createVersion(terms().fixedExpiryDate(expiryDate).build());
        entityManager.persist(version);
        MemberCoupon coupon = MemberCoupon.create(owner, version, CouponIssueSource.MANUAL,
                "request-" + policy.getId(), ISSUED_AT, expiresAt);
        entityManager.persist(coupon);
        return coupon;
    }

    private long historyCount(CouponHistoryType type) {
        return entityManager.createQuery("select count(h) from CouponHistory h where h.historyType = :type", Long.class)
                .setParameter("type", type).getSingleResult();
    }

    private void setTime(LocalDateTime now) {
        when(clock.instant()).thenReturn(now.toInstant(ZoneOffset.UTC));
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
