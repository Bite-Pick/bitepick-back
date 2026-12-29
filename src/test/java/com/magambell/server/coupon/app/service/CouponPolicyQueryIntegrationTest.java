package com.magambell.server.coupon.app.service;

import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.magambell.server.common.config.JpaAuditingConfig;
import com.magambell.server.common.config.QuerydslConfig;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.coupon.adapter.out.persistence.CouponPolicyCommandAdapter;
import com.magambell.server.coupon.adapter.out.persistence.CouponPolicyQueryAdapter;
import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.app.port.in.request.CouponPolicyListServiceRequest;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.domain.enums.CouponCostBearer;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@Import({QuerydslConfig.class, JpaAuditingConfig.class, CouponPolicyService.class, CouponPolicyQueryAdapter.class,
        CouponPolicyCommandAdapter.class})
class CouponPolicyQueryIntegrationTest {

    @Autowired private CouponPolicyUseCase policyUseCase;

    private Long revised;
    private Long percentage;

    @BeforeEach
    void setUp() {
        revised = create(CouponIssuanceMode.SINGLE_PER_MEMBER, "옛 제목");
        policyUseCase.revisePolicy(revised, terms().title("Welcome 100%").discountValue(2000).build());
        percentage = policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(CouponIssuanceMode.REPEATABLE,
                terms().title("정률 할인").discountType(CouponDiscountType.PERCENTAGE).discountValue(10)
                        .maximumDiscountAmount(1000).costBearer(CouponCostBearer.SHARED)
                        .platformSharePercent(50).storeSharePercent(50).build())).policyId();
        policyUseCase.changeIssuanceStatus(percentage, false);
    }

    @Test
    @DisplayName("목록에는 정책마다 최신 버전만 나오고 과거 버전의 제목으로는 검색되지 않는다")
    void searchesLatestVersionOnly() {
        assertThat(search(null, null, null, null, null)).extracting(CouponPolicyDTO::policyId, CouponPolicyDTO::versionNumber)
                .containsExactly(tuple(percentage, 1),
                        tuple(revised, 2));
        assertThat(search("옛 제목", null, null, null, null)).isEmpty();
        assertThat(search("welcome", null, null, null, null)).extracting(CouponPolicyDTO::policyId).containsExactly(revised);
    }

    @Test
    @DisplayName("검색어의 %와 _는 글자 그대로 찾고, 상태·발급 방식·할인 방식·부담 주체를 각각 적용한다")
    void appliesFilters() {
        assertThat(search("100%", null, null, null, null)).hasSize(1);
        assertThat(search("1_0", null, null, null, null)).isEmpty();
        assertThat(search(null, false, null, null, null)).extracting(CouponPolicyDTO::policyId).containsExactly(percentage);
        assertThat(search(null, null, CouponIssuanceMode.SINGLE_PER_MEMBER, null, null))
                .extracting(CouponPolicyDTO::policyId).containsExactly(revised);
        assertThat(search(null, null, null, CouponDiscountType.PERCENTAGE, CouponCostBearer.SHARED))
                .extracting(CouponPolicyDTO::policyId).containsExactly(percentage);
        assertThat(search(null, true, null, CouponDiscountType.PERCENTAGE, null)).isEmpty();
    }

    @Test
    @DisplayName("페이지를 나눠도 전체 건수를 유지한다")
    void paginates() {
        var page = policyUseCase.searchPolicies(new CouponPolicyListServiceRequest(2, 1, null, null, null, null, null));
        assertThat(page.getContent()).extracting(CouponPolicyDTO::policyId).containsExactly(revised);
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    @Test
    @DisplayName("변경 이력은 버전별 조건을 최신순으로 제공하고, 없는 정책은 찾을 수 없다고 알린다")
    void getsVersions() {
        List<CouponPolicyDTO> versions = policyUseCase.getPolicyVersions(revised);

        assertThat(versions).extracting(CouponPolicyDTO::versionNumber).containsExactly(2, 1);
        assertThat(versions).extracting(version -> version.terms().getDiscountValue()).containsExactly(2000, 1000);
        assertThat(versions).allSatisfy(version -> assertThat(version.versionCreatedAt()).isNotNull());
        assertThatThrownBy(() -> policyUseCase.getPolicyVersions(999L)).isInstanceOf(NotFoundException.class);
        assertThat(policyUseCase.getPolicies(List.of(revised, 999L))).extracting(CouponPolicyDTO::versionNumber).containsExactly(2);
    }

    private Long create(CouponIssuanceMode mode, String title) {
        return policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(mode, terms().title(title).build())).policyId();
    }

    private List<CouponPolicyDTO> search(String keyword, Boolean enabled, CouponIssuanceMode mode,
                                         CouponDiscountType type, CouponCostBearer bearer) {
        return policyUseCase.searchPolicies(new CouponPolicyListServiceRequest(1, 20, keyword, enabled, mode, type, bearer))
                .getContent();
    }
}
