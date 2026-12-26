package com.magambell.server.coupon.domain.entity;

import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.domain.enums.CouponCostBearer;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponValidityType;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class CouponPolicyTest {

    @Test
    @DisplayName("정책 조건은 새 버전으로 등록하고 기존 버전은 유지한다")
    void preservesPreviousVersion() {
        CouponPolicy policy = CouponPolicy.create(CouponIssuanceMode.SINGLE_PER_MEMBER);
        CouponPolicyVersion first = policy.createVersion(terms().build());
        CouponPolicyVersion second = policy.createVersion(first.getTerms().toBuilder()
                .title("변경된 혜택").discountValue(500).build());

        assertThat(first.getVersionNumber()).isEqualTo(1);
        assertThat(first.getTerms().getDiscountValue()).isEqualTo(1000);
        assertThat(second.getVersionNumber()).isEqualTo(2);
        assertThat(second.getTerms().getDiscountValue()).isEqualTo(500);
        assertThat(second.getPolicy()).isSameAs(first.getPolicy());
        assertThat(policy.getLatestVersionNumber()).isEqualTo(2);
    }

    @Test
    @DisplayName("정률·상대 기한·분담 정책을 저장할 수 있다")
    void supportsPercentageRelativeValidityAndSharedCost() {
        CouponPolicyTerms terms = terms()
                .discountType(CouponDiscountType.PERCENTAGE).discountValue(10).maximumDiscountAmount(2000)
                .validityType(CouponValidityType.DAYS_AFTER_ISSUE).fixedExpiryDate(null).validityDays(14)
                .costBearer(CouponCostBearer.SHARED).platformSharePercent(70).storeSharePercent(30)
                .build();

        assertThat(terms.getMaximumDiscountAmount()).isEqualTo(2000);
        assertThat(terms.getValidityDays()).isEqualTo(14);
        assertThat(terms.getPlatformSharePercent() + terms.getStoreSharePercent()).isEqualTo(100);
    }

    @Test
    @DisplayName("신규 발급 스위치는 정책 버전과 독립적이다")
    void changesIssuanceSwitchWithoutChangingTerms() {
        CouponPolicy policy = CouponPolicy.create(CouponIssuanceMode.SINGLE_PER_MEMBER);
        CouponPolicyVersion version = policy.createVersion(terms().build());

        policy.stopIssuance();
        assertThat(policy.isIssuanceEnabled()).isFalse();
        assertThat(version.getTerms().getDiscountValue()).isEqualTo(1000);
        policy.enableIssuance();
        assertThat(policy.isIssuanceEnabled()).isTrue();
        assertThat(policy.getLatestVersionNumber()).isEqualTo(1);
    }

    @ParameterizedTest
    @MethodSource("invalidTerms")
    @DisplayName("유효하지 않은 할인·기간·부담 조건을 거부한다")
    void rejectsInvalidTerms(Consumer<CouponPolicyTerms.CouponPolicyTermsBuilder> invalid) {
        var builder = terms();
        invalid.accept(builder);
        assertThatThrownBy(builder::build).isInstanceOf(InvalidRequestException.class)
                .extracting("errorCode").isEqualTo("INVALID_COUPON_POLICY");
    }

    static Stream<Consumer<CouponPolicyTerms.CouponPolicyTermsBuilder>> invalidTerms() {
        return Stream.of(
                b -> b.title(" "),
                b -> b.title("a".repeat(101)),
                b -> b.description(null),
                b -> b.description("a".repeat(1001)),
                b -> b.discountType(null),
                b -> b.discountValue(0),
                b -> b.minimumOrderAmount(-1),
                b -> b.maximumDiscountAmount(1000),
                b -> b.discountType(CouponDiscountType.PERCENTAGE).discountValue(101).maximumDiscountAmount(1000),
                b -> b.discountType(CouponDiscountType.PERCENTAGE),
                b -> b.discountType(CouponDiscountType.PERCENTAGE).maximumDiscountAmount(0),
                b -> b.validityType(null),
                b -> b.fixedExpiryDate(null),
                b -> b.validityDays(14),
                b -> b.validityType(CouponValidityType.DAYS_AFTER_ISSUE).fixedExpiryDate(null).validityDays(0),
                b -> b.validityType(CouponValidityType.DAYS_AFTER_ISSUE).validityDays(14),
                b -> b.issuanceEndsAt(LocalDateTime.of(2025, 1, 1, 0, 0)),
                b -> b.issuanceEndsAt(LocalDateTime.of(2025, 12, 31, 3, 0)),
                b -> b.costBearer(null),
                b -> b.platformSharePercent(101).storeSharePercent(-1),
                b -> b.platformSharePercent(50).storeSharePercent(40),
                b -> b.platformSharePercent(70).storeSharePercent(30),
                b -> b.costBearer(CouponCostBearer.STORE),
                b -> b.costBearer(CouponCostBearer.SHARED)
        );
    }

    @Test
    @DisplayName("잘못된 버전 생성 요청은 버전 번호를 증가시키지 않는다")
    void invalidVersionDoesNotIncrementNumber() {
        CouponPolicy policy = CouponPolicy.create(CouponIssuanceMode.SINGLE_PER_MEMBER);
        assertThatThrownBy(() -> policy.createVersion(null)).isInstanceOf(InvalidRequestException.class);
        assertThat(policy.getLatestVersionNumber()).isZero();
        assertThatThrownBy(() -> CouponPolicy.create(null)).isInstanceOf(InvalidRequestException.class);
    }
}
