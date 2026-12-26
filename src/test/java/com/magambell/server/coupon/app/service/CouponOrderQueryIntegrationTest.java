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
import com.magambell.server.coupon.adapter.out.persistence.CouponOrderQueryAdapter;
import com.magambell.server.coupon.app.port.in.CouponOrderQueryUseCase;
import com.magambell.server.coupon.app.port.in.dto.CouponQuoteDTO;
import com.magambell.server.coupon.app.port.in.request.AvailableCouponListServiceRequest;
import com.magambell.server.coupon.app.port.in.request.CouponQuoteServiceRequest;
import com.magambell.server.coupon.domain.entity.CouponPolicy;
import com.magambell.server.coupon.domain.entity.CouponPolicyTerms;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponIssueSource;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.goods.adapter.out.persistence.GoodsQueryAdapter;
import com.magambell.server.goods.app.port.in.dto.RegisterGoodsDTO;
import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.goods.domain.enums.SaleStatus;
import com.magambell.server.store.app.port.in.dto.RegisterStoreDTO;
import com.magambell.server.store.domain.entity.Store;
import com.magambell.server.store.domain.enums.Approved;
import com.magambell.server.store.domain.enums.Bank;
import com.magambell.server.user.adapter.out.persistence.UserQueryAdapter;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Import({QuerydslConfig.class, JpaAuditingConfig.class, CouponOrderQueryService.class, CouponOrderQueryAdapter.class,
        UserQueryAdapter.class, GoodsQueryAdapter.class})
class CouponOrderQueryIntegrationTest {

    @Autowired private EntityManager entityManager;
    @Autowired private CouponOrderQueryUseCase couponOrderQueryUseCase;
    @MockBean(name = "couponClock") private Clock clock;

    private User customer;
    private Goods goods;

    @BeforeEach
    void setUp() {
        setTime(ISSUED_AT.plusHours(1));
        customer = customer("customer");
        entityManager.persist(customer);
        User owner = user("owner", UserRole.OWNER);
        entityManager.persist(owner);
        Store store = new RegisterStoreDTO("테스트 매장", "서울", 37.5, 127.0, "대표", "01012345678", "123123",
                Bank.KB국민, "123456", List.of(), Approved.APPROVED, owner, null, null).toEntity();
        owner.addStore(store);
        entityManager.persist(store);
        goods = Goods.create(new RegisterGoodsDTO("바이트백", ISSUED_AT, ISSUED_AT.plusHours(8),
                100, 10000, 45, 5555, store, List.of()));
        store.addGoods(goods);
        goods.changeStatus(owner, SaleStatus.ON, ISSUED_AT);
        entityManager.persist(goods);
    }

    @Test
    @DisplayName("서버 상품 판매가·수량으로 정액·정률 쿠폰의 예상 결제액을 계산한다")
    void calculatesQuotesFromServerSalePrice() {
        MemberCoupon fixed = coupon(customer, terms().build(), EXPIRES_AT);
        MemberCoupon percentage = coupon(customer, terms().discountType(CouponDiscountType.PERCENTAGE)
                .discountValue(15).maximumDiscountAmount(5000).build(), EXPIRES_AT);
        var fixedQuote = quote(fixed.getId(), 2);
        var percentageQuote = quote(percentage.getId(), 2);

        assertThat(fixedQuote.unitPrice()).isEqualTo(5555);
        assertThat(fixedQuote.amounts().orderAmount()).isEqualTo(11110);
        assertThat(fixedQuote.amounts().discountAmount()).isEqualTo(1000);
        assertThat(fixedQuote.amounts().paymentAmount()).isEqualTo(10110);
        assertThat(percentageQuote.amounts().discountAmount()).isEqualTo(1667);
        assertThat(percentageQuote.amounts().paymentAmount()).isEqualTo(9443);
    }

    @Test
    @DisplayName("쿠폰을 선택하지 않으면 서버의 현재 상품 가격으로 미적용 금액을 반환한다")
    void quotesWithoutCouponUsingCurrentPrice() {
        goods.editByAdmin(goods.getName(), goods.getStartTime(), goods.getEndTime(), 10000, 50,
                4444, null, SaleStatus.ON);
        var result = quote(null, 2);
        assertThat(result.memberCouponId()).isNull();
        assertThat(result.amounts().orderAmount()).isEqualTo(8888);
        assertThat(result.amounts().discountAmount()).isZero();
        assertThat(result.amounts().paymentAmount()).isEqualTo(8888);
    }

    @Test
    @DisplayName("상태·만료·최소 주문 금액·소유자를 SQL에서 필터링한 뒤 페이징한다")
    void filtersBeforePagingAndCountsOnlyApplicableCoupons() {
        MemberCoupon first = coupon(customer, terms().build(), EXPIRES_AT.plusDays(1));
        MemberCoupon second = coupon(customer, terms().minimumOrderAmount(10000).build(), EXPIRES_AT.plusDays(1));
        coupon(customer, terms().minimumOrderAmount(12000).build(), EXPIRES_AT.plusDays(1));
        coupon(customer, terms().build(), EXPIRES_AT);
        MemberCoupon reserved = coupon(customer, terms().build(), EXPIRES_AT.plusDays(1));
        ReflectionTestUtils.setField(reserved, "status", MemberCouponStatus.RESERVED);
        MemberCoupon used = coupon(customer, terms().build(), EXPIRES_AT.plusDays(1));
        ReflectionTestUtils.setField(used, "status", MemberCouponStatus.USED);
        MemberCoupon expired = coupon(customer, terms().build(), EXPIRES_AT);
        expired.expireIfNecessary(EXPIRES_AT);
        User other = customer("other");
        entityManager.persist(other);
        coupon(other, terms().build(), EXPIRES_AT.plusDays(1));
        entityManager.flush();
        entityManager.clear();
        setTime(EXPIRES_AT);

        var firstPage = couponOrderQueryUseCase.getAvailableCoupons(
                new AvailableCouponListServiceRequest(goods.getId(), 2, 1, 1), customer.getId());
        var secondPage = couponOrderQueryUseCase.getAvailableCoupons(
                new AvailableCouponListServiceRequest(goods.getId(), 2, 2, 1), customer.getId());
        assertThat(firstPage.totalElements()).isEqualTo(2);
        assertThat(firstPage.totalPages()).isEqualTo(2);
        assertThat(firstPage.hasNext()).isTrue();
        assertThat(firstPage.coupons()).singleElement().satisfies(item ->
                assertThat(item.coupon().memberCouponId()).isEqualTo(second.getId()));
        assertThat(secondPage.coupons()).singleElement().satisfies(item ->
                assertThat(item.coupon().memberCouponId()).isEqualTo(first.getId()));
        assertThat(secondPage.hasNext()).isFalse();
    }

    @Test
    @DisplayName("최소 주문 금액은 원가가 아닌 판매가 합계로 판단하고 경계 금액을 포함한다")
    void usesSaleSubtotalForMinimumAmount() {
        MemberCoupon coupon = coupon(customer, terms().minimumOrderAmount(11110).build(), EXPIRES_AT);
        assertThatThrownBy(() -> quote(coupon.getId(), 1)).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo("COUPON_MINIMUM_ORDER_AMOUNT_NOT_MET");
        assertThat(quote(coupon.getId(), 2).amounts().discountAmount()).isEqualTo(1000);
    }

    @ParameterizedTest
    @EnumSource(value = MemberCouponStatus.class, names = {"RESERVED", "USED", "EXPIRED"})
    @DisplayName("예약·사용·만료 상태의 선택 쿠폰은 거부한다")
    void rejectsUnavailableCoupon(MemberCouponStatus status) {
        MemberCoupon coupon = coupon(customer, terms().build(), EXPIRES_AT);
        ReflectionTestUtils.setField(coupon, "status", status);
        assertThatThrownBy(() -> quote(coupon.getId(), 1)).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo("COUPON_NOT_AVAILABLE");
    }

    @Test
    @DisplayName("만료 배치가 실행되지 않았어도 만료 시각부터 선택 쿠폰을 거부한다")
    void rejectsExpiredCouponBeforeBatch() {
        MemberCoupon coupon = coupon(customer, terms().build(), EXPIRES_AT);
        setTime(EXPIRES_AT);
        assertThatThrownBy(() -> quote(coupon.getId(), 1)).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo("COUPON_NOT_AVAILABLE");
    }

    @Test
    @DisplayName("타인 쿠폰과 존재하지 않는 쿠폰을 같은 오류로 처리한다")
    void rejectsForeignOrMissingCoupon() {
        User other = customer("other");
        entityManager.persist(other);
        MemberCoupon foreign = coupon(other, terms().build(), EXPIRES_AT);
        assertThatThrownBy(() -> quote(foreign.getId(), 1)).isInstanceOf(NotFoundException.class)
                .extracting("errorCode").isEqualTo("MEMBER_COUPON_NOT_FOUND");
        assertThatThrownBy(() -> quote(Long.MAX_VALUE, 1)).isInstanceOf(NotFoundException.class)
                .extracting("errorCode").isEqualTo("MEMBER_COUPON_NOT_FOUND");
    }

    @Test
    @DisplayName("할인 효과 0원과 전액 할인 쿠폰은 목록·견적에서 모두 제외한다")
    void excludesZeroAndFullDiscounts() {
        goods.editByAdmin(goods.getName(), goods.getStartTime(), goods.getEndTime(), 10000, 99, 49, null, SaleStatus.ON);
        MemberCoupon zero = coupon(customer, terms().minimumOrderAmount(0).discountType(CouponDiscountType.PERCENTAGE)
                .discountValue(1).maximumDiscountAmount(1000).build(), EXPIRES_AT);
        MemberCoupon full = coupon(customer, terms().minimumOrderAmount(0).discountValue(1000).build(), EXPIRES_AT);
        MemberCoupon valid = coupon(customer, terms().minimumOrderAmount(0).discountValue(1).build(), EXPIRES_AT);
        var available = couponOrderQueryUseCase.getAvailableCoupons(
                new AvailableCouponListServiceRequest(goods.getId(), 1, 1, 20), customer.getId());
        assertThat(available.totalElements()).isEqualTo(1);
        assertThat(available.coupons()).singleElement().satisfies(item -> {
            assertThat(item.coupon().memberCouponId()).isEqualTo(valid.getId());
            assertThat(item.amounts().discountAmount()).isEqualTo(1);
            assertThat(item.amounts().paymentAmount()).isEqualTo(48);
        });
        assertThatThrownBy(() -> quote(zero.getId(), 1)).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo("COUPON_NOT_APPLICABLE");
        assertThatThrownBy(() -> quote(full.getId(), 1)).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo("COUPON_NOT_APPLICABLE");
    }

    @ParameterizedTest
    @CsvSource({"49,0", "50,1", "99,1", "100,1"})
    @DisplayName("정률 반올림의 0.5원 경계에서 목록 필터와 실제 견적이 일치한다")
    void matchesRoundingBoundaryInSqlAndDomain(int price, int applicableCount) {
        goods.editByAdmin(goods.getName(), goods.getStartTime(), goods.getEndTime(), price, 0, price, null, SaleStatus.ON);
        MemberCoupon coupon = coupon(customer, terms().minimumOrderAmount(0).discountType(CouponDiscountType.PERCENTAGE)
                .discountValue(1).maximumDiscountAmount(1000).build(), EXPIRES_AT);
        var page = couponOrderQueryUseCase.getAvailableCoupons(
                new AvailableCouponListServiceRequest(goods.getId(), 1, 1, 20), customer.getId());
        assertThat(page.totalElements()).isEqualTo(applicableCount);
        if (applicableCount == 1) {
            assertThat(quote(coupon.getId(), 1).amounts().discountAmount()).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("반올림 전액 할인은 제외하지만 최대 할인액으로 금액이 남는 쿠폰은 제공한다")
    void filtersRoundedFullDiscountAfterApplyingMaximum() {
        goods.editByAdmin(goods.getName(), goods.getStartTime(), goods.getEndTime(), 49, 0, 49, null, SaleStatus.ON);
        MemberCoupon roundedFull = coupon(customer, terms().minimumOrderAmount(0).discountType(CouponDiscountType.PERCENTAGE)
                .discountValue(99).maximumDiscountAmount(1000).build(), EXPIRES_AT);
        MemberCoupon capped = coupon(customer, terms().minimumOrderAmount(0).discountType(CouponDiscountType.PERCENTAGE)
                .discountValue(100).maximumDiscountAmount(48).build(), EXPIRES_AT);
        coupon(customer, terms().minimumOrderAmount(0).discountValue(49).build(), EXPIRES_AT);
        var page = couponOrderQueryUseCase.getAvailableCoupons(
                new AvailableCouponListServiceRequest(goods.getId(), 1, 1, 1), customer.getId());
        assertThat(page.totalElements()).isEqualTo(1);
        assertThat(page.coupons()).singleElement().satisfies(item -> {
            assertThat(item.coupon().memberCouponId()).isEqualTo(capped.getId());
            assertThat(item.amounts().discountAmount()).isEqualTo(48);
            assertThat(item.amounts().paymentAmount()).isEqualTo(1);
        });
        assertThatThrownBy(() -> quote(roundedFull.getId(), 1)).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo("COUPON_NOT_APPLICABLE");
    }

    @Test
    @DisplayName("큰 주문액의 정률 쿠폰도 SQL과 도메인에서 오버플로 없이 계산한다")
    void handlesLargeAmountInSqlAndDomain() {
        goods.editByAdmin(goods.getName(), goods.getStartTime(), goods.getEndTime(), Integer.MAX_VALUE, 0,
                Integer.MAX_VALUE, null, SaleStatus.ON);
        coupon(customer, terms().discountType(CouponDiscountType.PERCENTAGE).discountValue(50)
                .maximumDiscountAmount(Integer.MAX_VALUE).build(), EXPIRES_AT);
        var result = couponOrderQueryUseCase.getAvailableCoupons(
                new AvailableCouponListServiceRequest(goods.getId(), 1, 1, 20), customer.getId());
        assertThat(result.coupons()).singleElement().satisfies(item ->
                assertThat(item.amounts().discountAmount()).isEqualTo(1073741824));
        assertThatThrownBy(() -> quote(null, 2)).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo("INVALID_TOTAL_PRICE");
    }

    @Test
    @DisplayName("기존 상품 정책의 판매가 0원은 미적용 견적을 허용하고 추가 할인 쿠폰은 제공하지 않는다")
    void preservesZeroSalePriceConvention() {
        goods.editByAdmin(goods.getName(), goods.getStartTime(), goods.getEndTime(), 0, 0, 0, null, SaleStatus.ON);
        MemberCoupon coupon = coupon(customer, terms().minimumOrderAmount(0).build(), EXPIRES_AT);
        assertThat(quote(null, 1).amounts().paymentAmount()).isZero();
        assertThat(couponOrderQueryUseCase.getAvailableCoupons(
                new AvailableCouponListServiceRequest(goods.getId(), 1, 1, 20), customer.getId()).totalElements()).isZero();
        assertThatThrownBy(() -> quote(coupon.getId(), 1)).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo("COUPON_NOT_APPLICABLE");
    }

    @Test
    @DisplayName("정책 변경·신규 발급 중단 후에도 보유 쿠폰의 과거 조건으로 계산한다")
    void preservesIssuedVersionForCalculation() {
        MemberCoupon coupon = coupon(customer, terms().build(), EXPIRES_AT);
        entityManager.persist(coupon.getPolicy().createVersion(terms().discountValue(500).build()));
        coupon.getPolicy().stopIssuance();
        assertThat(quote(coupon.getId(), 1).amounts().discountAmount()).isEqualTo(1000);
    }

    @Test
    @DisplayName("조회는 주문·결제·쿠폰 예약·재고·이력을 변경하지 않는다")
    void previewDoesNotMutateTransactionalState() {
        MemberCoupon coupon = coupon(customer, terms().build(), EXPIRES_AT);
        entityManager.flush();
        long histories = count("CouponHistory");
        quote(coupon.getId(), 1);
        couponOrderQueryUseCase.getAvailableCoupons(
                new AvailableCouponListServiceRequest(goods.getId(), 1, 1, 20), customer.getId());
        assertThat(coupon.getStatus()).isEqualTo(MemberCouponStatus.AVAILABLE);
        assertThat(coupon.getReservedOrderId()).isNull();
        assertThat(goods.getStockQuantity()).isEqualTo(100);
        assertThat(count("CouponHistory")).isEqualTo(histories);
        assertThat(count("Order")).isZero();
        assertThat(count("Payment")).isZero();
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"OWNER", "ADMIN"})
    @DisplayName("서비스에서도 고객 외 계정의 주문 쿠폰 조회를 차단한다")
    void rejectsNonCustomer(UserRole role) {
        User nonCustomer = user("non-customer", role);
        entityManager.persist(nonCustomer);
        assertThatThrownBy(() -> couponOrderQueryUseCase.getQuote(
                new CouponQuoteServiceRequest(goods.getId(), 1, null), nonCustomer.getId()))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    @DisplayName("없는 상품 및 잘못된 내부 입력을 거부한다")
    void rejectsMissingGoodsAndInvalidInput() {
        assertThatThrownBy(() -> couponOrderQueryUseCase.getQuote(
                new CouponQuoteServiceRequest(Long.MAX_VALUE, 1, null), customer.getId()))
                .isInstanceOf(NotFoundException.class).extracting("errorCode").isEqualTo("GOODS_NOT_FOUND");
        assertThatThrownBy(() -> new CouponQuoteServiceRequest(goods.getId(), 0, null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> new AvailableCouponListServiceRequest(goods.getId(), 1, 0, 20))
                .isInstanceOf(InvalidRequestException.class);
    }

    private CouponQuoteDTO quote(Long couponId, int quantity) {
        return couponOrderQueryUseCase.getQuote(new CouponQuoteServiceRequest(goods.getId(), quantity, couponId), customer.getId());
    }

    private MemberCoupon coupon(User owner, CouponPolicyTerms policyTerms, LocalDateTime expiresAt) {
        CouponPolicy policy = CouponPolicy.create(CouponIssuanceMode.REPEATABLE);
        entityManager.persist(policy);
        var version = policy.createVersion(policyTerms);
        entityManager.persist(version);
        MemberCoupon coupon = MemberCoupon.create(owner, version, CouponIssueSource.MANUAL,
                "event-" + policy.getId(), ISSUED_AT, expiresAt);
        entityManager.persist(coupon);
        return coupon;
    }

    private long count(String entityName) {
        return entityManager.createQuery("select count(e) from " + entityName + " e", Long.class).getSingleResult();
    }

    private void setTime(LocalDateTime now) {
        when(clock.instant()).thenReturn(now.toInstant(ZoneOffset.UTC));
    }
}
