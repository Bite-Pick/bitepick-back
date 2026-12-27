package com.magambell.server.coupon.domain.entity;

import static com.magambell.server.coupon.domain.CouponTestFixture.EXPIRES_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.ISSUED_AT;
import static com.magambell.server.coupon.domain.CouponTestFixture.customer;
import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.user.domain.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Import({QuerydslConfig.class, JpaAuditingConfig.class})
class CouponPersistenceTest {

    @Autowired
    private TestEntityManager entityManager;

    @Test
    @DisplayName("보유 쿠폰과 발급 이력을 저장하고 과거 정책 조건을 재조회한다")
    void persistsCouponWithImmutableVersionAndHistory() {
        User user = entityManager.persist(customer("customer"));
        CouponPolicyVersion first = persistVersion(CouponIssuanceMode.SINGLE_PER_MEMBER);
        MemberCoupon coupon = entityManager.persist(coupon(user, first, "first"));
        CouponPolicy policy = first.getPolicy();
        entityManager.persist(policy.createVersion(terms().discountValue(500).build()));
        policy.stopIssuance();
        entityManager.flush();
        Long id = coupon.getId();
        entityManager.clear();

        MemberCoupon reloaded = entityManager.find(MemberCoupon.class, id);
        assertThat(reloaded.getPolicyVersion().getTerms().getDiscountValue()).isEqualTo(1000);
        assertThat(reloaded.getPolicy().isIssuanceEnabled()).isFalse();
        assertThat(reloaded.getPolicy().getLatestVersionNumber()).isEqualTo(2);
        assertThat(reloaded.getStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
        assertThat(reloaded.getExpiresAt()).isEqualTo(EXPIRES_AT);
        assertThat(reloaded.getHistories()).singleElement().satisfies(history -> {
            assertThat(history.getId()).isNotNull();
            assertThat(history.getOccurredAt()).isEqualTo(ISSUED_AT);
        });
    }

    @Test
    @DisplayName("정책 버전이 바뀌어도 동일 회원의 일반 정책 중복 발급을 DB에서 차단한다")
    void rejectsDuplicateSinglePolicyAcrossVersions() {
        User user = entityManager.persist(customer("customer"));
        CouponPolicyVersion first = persistVersion(CouponIssuanceMode.SINGLE_PER_MEMBER);
        entityManager.persist(coupon(user, first, "first"));
        CouponPolicyVersion next = entityManager.persist(first.getPolicy().createVersion(terms().build()));
        entityManager.flush();

        assertThatThrownBy(() -> {
            entityManager.persist(coupon(user, next, "second"));
            entityManager.flush();
        }).isInstanceOf(ConstraintViolationException.class)
                .hasMessageContaining("UK_MEMBER_COUPON_POLICY_SLOT");
    }

    @Test
    @DisplayName("반복 발급 정책은 새로운 요청에만 추가 발급하고 같은 요청은 차단한다")
    void repeatablePolicyStillRejectsDuplicateRequests() {
        User user = entityManager.persist(customer("customer"));
        CouponPolicyVersion version = persistVersion(CouponIssuanceMode.REPEATABLE);
        entityManager.persist(coupon(user, version, "first"));
        entityManager.persist(coupon(user, version, "second"));
        entityManager.flush();

        assertThatThrownBy(() -> {
            entityManager.persist(coupon(user, version, "first"));
            entityManager.flush();
        }).isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    @DisplayName("같은 보상 이벤트의 서로 다른 수신자에게는 각각 발급할 수 있다")
    void permitsDifferentRecipientsOfSameEvent() {
        User first = entityManager.persist(customer("first"));
        User second = entityManager.persist(customer("second"));
        CouponPolicyVersion version = persistVersion(CouponIssuanceMode.SINGLE_PER_MEMBER);
        entityManager.persist(coupon(first, version, "shared-event"));
        entityManager.persist(coupon(second, version, "shared-event"));
        entityManager.flush();

        assertThat(entityManager.getEntityManager()
                .createQuery("select count(c) from MemberCoupon c", Long.class).getSingleResult()).isEqualTo(2L);
    }

    @Test
    @DisplayName("정책의 동시 버전 생성은 낙관적 잠금으로 충돌을 감지한다")
    void detectsStalePolicyUpdates() {
        CouponPolicyVersion version = persistVersion(CouponIssuanceMode.SINGLE_PER_MEMBER);
        CouponPolicy policy = version.getPolicy();
        entityManager.flush();
        entityManager.detach(policy);

        EntityManager em = entityManager.getEntityManager();
        CouponPolicy current = em.find(CouponPolicy.class, policy.getId());
        current.stopIssuance();
        em.flush();

        policy.createVersion(terms().build());
        assertThatThrownBy(() -> {
            em.merge(policy);
            em.flush();
        }).isInstanceOf(OptimisticLockException.class);
    }

    private CouponPolicyVersion persistVersion(CouponIssuanceMode mode) {
        CouponPolicy policy = entityManager.persist(CouponPolicy.create(mode));
        return entityManager.persist(policy.createVersion(terms().build()));
    }

    private MemberCoupon coupon(User user, CouponPolicyVersion version, String request) {
        return MemberCoupon.create(user, version, CouponIssueSource.MANUAL, request, ISSUED_AT, EXPIRES_AT);
    }
}
