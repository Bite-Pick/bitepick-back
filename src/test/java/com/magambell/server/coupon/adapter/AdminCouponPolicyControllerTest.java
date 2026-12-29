package com.magambell.server.coupon.adapter;

import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.magambell.server.auth.app.service.JwtService;
import com.magambell.server.common.security.SecurityConfig;
import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.app.port.in.request.CouponPolicyListServiceRequest;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.domain.entity.CouponPolicyTerms;
import com.magambell.server.coupon.domain.enums.CouponDiscountType;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(AdminCouponPolicyController.class)
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class AdminCouponPolicyControllerTest {

    private static final String PATH = "/api/v1/admin/coupon-policies";
    private static final String TOKEN = "Bearer admin-test";
    private static final String TERMS = """
            {"title":"신규 할인","discountType":"FIXED_AMOUNT","discountValue":1000,"minimumOrderAmount":5000,
             "validityType":"FIXED_DATE","fixedExpiryDate":"2026-01-03",
             "issuanceStartsAt":"2026-01-01T00:00:00+09:00","issuanceEndsAt":"2026-01-02T00:00:00+09:00",
             "costBearer":"PLATFORM","platformSharePercent":100,"storeSharePercent":0}""";

    @Autowired private MockMvc mockMvc;
    @MockBean private CouponPolicyUseCase couponPolicyUseCase;
    @MockBean private JwtService jwtService;

    @Test
    @DisplayName("한국 시간으로 받은 발급 기간을 UTC 조건으로 바꿔 정책을 등록하고 ID를 문자열로 응답한다")
    void createsPolicy() throws Exception {
        authenticate(UserRole.ADMIN);
        given(couponPolicyUseCase.createPolicy(any())).willReturn(policy(1));

        mockMvc.perform(json(post(PATH), "{\"issuanceMode\":\"REPEATABLE\",\"terms\":" + TERMS + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policyId").value("612345678901234567"))
                .andExpect(jsonPath("$.data.versionNumber").value(1))
                .andExpect(jsonPath("$.data.issuanceStartsAt").value("2025-12-31T12:00:00+09:00"));

        var captor = ArgumentCaptor.forClass(CreateCouponPolicyServiceRequest.class);
        verify(couponPolicyUseCase).createPolicy(captor.capture());
        assertThat(captor.getValue().issuanceMode()).isEqualTo(CouponIssuanceMode.REPEATABLE);
        CouponPolicyTerms terms = captor.getValue().terms();
        assertThat(terms.getDescription()).isEmpty();
        assertThat(terms.getIssuanceStartsAt()).isEqualTo(LocalDateTime.of(2025, 12, 31, 15, 0));
        assertThat(terms.getIssuanceEndsAt()).isEqualTo(LocalDateTime.of(2026, 1, 1, 15, 0));
    }

    @Test
    @DisplayName("변경 요청은 해당 정책의 새 버전으로 처리하고, 발급 중단은 정책 단위로 처리한다")
    void revisesAndStopsPolicy() throws Exception {
        authenticate(UserRole.ADMIN);
        given(couponPolicyUseCase.revisePolicy(eq(7L), any())).willReturn(policy(2));

        mockMvc.perform(json(post(PATH + "/7/versions"), TERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNumber").value(2));
        mockMvc.perform(json(patch(PATH + "/7/issuance"), "{\"enabled\":false}")).andExpect(status().isOk());

        verify(couponPolicyUseCase).changeIssuanceStatus(7L, false);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "\"신규 할인\"|\" \"",
            "\"discountValue\":1000|\"discountValue\":0",
            "\"discountType\":\"FIXED_AMOUNT\",|''",
            "\"platformSharePercent\":100|\"platformSharePercent\":50",
            "2026-01-02T00:00:00+09:00|2025-12-01T00:00:00+09:00",
            "2026-01-02T00:00:00+09:00|2026-01-02T00:00:00"
    })
    @DisplayName("잘못된 쿠폰 조건은 400으로 거부한다")
    void rejectsInvalidTerms(String from, String to) throws Exception {
        authenticate(UserRole.ADMIN);
        String body = TERMS.replace(from, to == null ? "" : to);
        assertThat(body).isNotEqualTo(TERMS);

        mockMvc.perform(json(post(PATH + "/7/versions"), body)).andExpect(status().isBadRequest());
        verifyNoInteractions(couponPolicyUseCase);
    }

    @Test
    @DisplayName("신규 발급 여부를 생략하면 중단으로 처리하지 않고 거부한다")
    void requiresIssuanceFlag() throws Exception {
        authenticate(UserRole.ADMIN);
        mockMvc.perform(json(patch(PATH + "/7/issuance"), "{}")).andExpect(status().isBadRequest());
        verifyNoInteractions(couponPolicyUseCase);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"OWNER", "CUSTOMER"})
    @DisplayName("관리자가 아니면 정책을 변경할 수 없다")
    void rejectsOtherRoles(UserRole role) throws Exception {
        authenticate(role);
        mockMvc.perform(json(patch(PATH + "/7/issuance"), "{\"enabled\":false}")).andExpect(status().isForbidden());
        verifyNoInteractions(couponPolicyUseCase);
    }

    @Test
    @DisplayName("목록은 1부터 시작하는 페이지와 검색 조건을 전달하고 페이지 정보를 응답한다")
    void searchesPolicies() throws Exception {
        authenticate(UserRole.ADMIN);
        given(couponPolicyUseCase.searchPolicies(any()))
                .willReturn(new PageImpl<>(List.of(policy(3)), PageRequest.of(1, 1), 3));

        mockMvc.perform(get(PATH).header("Authorization", TOKEN).param("page", "2").param("size", "1")
                        .param("keyword", " 신규 ").param("issuanceEnabled", "true").param("discountType", "FIXED_AMOUNT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].versionNumber").value(3))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.hasNext").value(true));
        verify(couponPolicyUseCase).searchPolicies(
                new CouponPolicyListServiceRequest(2, 1, "신규", true, null, CouponDiscountType.FIXED_AMOUNT, null));

        mockMvc.perform(get(PATH).header("Authorization", TOKEN).param("size", "101")).andExpect(status().isBadRequest());
    }

    private CouponPolicyDTO policy(int version) {
        return new CouponPolicyDTO(612345678901234567L, 1L, version, true, CouponIssuanceMode.REPEATABLE, terms().build(),
                LocalDateTime.of(2026, 1, 1, 0, 0));
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.header("Authorization", TOKEN).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private void authenticate(UserRole role) {
        given(jwtService.isValidJwtToken(TOKEN)).willReturn(true);
        given(jwtService.getJwtUserId(TOKEN)).willReturn(42L);
        given(jwtService.getJwtUserRole(TOKEN)).willReturn(role);
    }
}
