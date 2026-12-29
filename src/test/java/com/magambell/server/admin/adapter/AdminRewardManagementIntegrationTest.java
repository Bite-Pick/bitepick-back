package com.magambell.server.admin.adapter;

import static com.magambell.server.coupon.domain.CouponTestFixture.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.magambell.server.auth.app.service.JwtService;
import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.payment.app.port.out.PortOnePort;
import com.magambell.server.user.app.port.in.dto.UserEmailDTO;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.VerificationStatus;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 관리자가 API로 바꾼 정책·코드·팀 구성이 고객의 가입과 코드 등록에 반영되는지 실제 HTTP API로 검증한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminRewardManagementIntegrationTest {

    private static final String POLICIES = "/api/v1/admin/coupon-policies";
    private static final String SETTINGS = "/api/v1/admin/referral-reward-settings";
    private static final String CODES = "/api/v1/admin/promotion-codes";
    private static final String SUPPORTERS = "/api/v1/admin/supporters";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockBean private PortOnePort portOnePort;
    @MockBean private NotificationUseCase notificationUseCase;

    private String admin;

    @BeforeEach
    void setUp() {
        User user = user("admin", UserRole.ADMIN);
        tx(() -> entityManager.persist(user));
        admin = jwtService.createJwtToken(user.getId(), UserRole.ADMIN).accessToken();
    }

    @AfterEach
    void cleanCommittedFixtures() {
        tx(() -> List.of("SupportersMember", "SupportersTeam", "RewardGrant", "Referral", "CodeRegistration", "RewardCode",
                        "ReferralRewardSetting", "CouponHistory", "MemberCoupon", "CouponPolicyVersion", "CouponPolicy",
                        "RefreshToken", "UserEmail", "User")
                .forEach(name -> entityManager.createQuery("delete from " + name).executeUpdate()));
    }

    @Test
    @DisplayName("정책 새 버전은 이후 가입부터 적용되고, 추천 혜택 운영을 중단하면 추천 가입만 막힌다")
    void appliesPolicyAndSettingChanges() throws Exception {
        String policyId = createPolicy(1000);
        Map<String, Object> reward = Map.of("inviterPolicyId", policyId, "friendPolicyId", policyId);
        call(post(SETTINGS), Map.of("enabled", true, "registrationReward", reward));
        String inviter = signUp("inviter", null);
        String code = data(get("/api/v1/reward-code/me"), inviter).get("code").asText();

        String before = signUp("before", code);
        call(post(POLICIES + "/" + policyId + "/versions"), terms(2000));
        String after = signUp("after", code);
        assertThat(discount(before)).isEqualTo(1000);
        assertThat(discount(after)).isEqualTo(2000);
        assertThat(data(get(POLICIES + "/" + policyId + "/versions"), admin).toString()).contains("1000", "2000");

        call(post(SETTINGS), Map.of("enabled", false));
        verifyEmail("late");
        perform(json(post("/api/v1/user/register"), signUpBody("late", code)), null, 400);
        perform(json(post("/api/v1/user/register"), signUpBody("late", "")), null, 200);
        assertThat(data(get(SETTINGS + "/current"), admin).get("enabled").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("바이트픽 코드의 중단·재개와 한도 변경이 등록에 반영되고 등록 이력에 남는다")
    void operatesPromotionCode() throws Exception {
        String policyId = createPolicy(700);
        String codeId = call(post(CODES), Map.of("code", "welcome", "couponPolicyId", policyId, "issuanceLimit", 1))
                .get("rewardCodeId").asText();
        String first = signUp("first", null);
        String second = signUp("second", null);
        perform(registration(), first, 200);
        assertThat(perform(registration(), second, 400).toString()).contains("REWARD_CODE_LIMIT_REACHED");

        call(put(CODES + "/" + codeId), Map.of("code", "WELCOME", "couponPolicyId", policyId, "issuanceLimit", 2));
        call(patch(CODES + "/" + codeId + "/status"), Map.of("active", false));
        perform(registration(), second, 400);
        call(patch(CODES + "/" + codeId + "/status"), Map.of("active", true));
        perform(registration(), second, 200);
        assertThat(perform(json(put(CODES + "/" + codeId), Map.of("code", "WELCOME", "couponPolicyId", policyId,
                "issuanceLimit", 1)), admin, 400).toString()).contains("REWARD_CODE_LIMIT_BELOW_ISSUED");

        JsonNode found = data(get(CODES).param("keyword", "welc").param("active", "true"), admin).at("/content/0");
        assertThat(found.get("issuedCount").asInt()).isEqualTo(2);
        assertThat(found.get("remainingCount").asInt()).isZero();
        assertThat(found.get("registrantCount").asInt()).isEqualTo(2);
        JsonNode history = data(get(CODES + "/" + codeId + "/registrations"), admin);
        assertThat(history.get("totalElements").asInt()).isEqualTo(2);
        assertThat(history.at("/content/0/name").asText()).isEqualTo("second");
        assertThat(history.at("/content/0/grantStatus").asText()).isEqualTo("ISSUED");
    }

    @Test
    @DisplayName("회원이 팀을 옮기거나 팀이 삭제되면 성과의 소속이 바뀌고, 고객의 코드와 쿠폰은 유지된다")
    void changesTeams() throws Exception {
        String policyId = createPolicy(1000);
        call(post(SETTINGS), Map.of("enabled", true, "registrationReward", Map.of("inviterPolicyId", policyId)));
        String kim = signUp("kim", null);
        signUp("lee", null);
        String code = data(get("/api/v1/reward-code/me"), kim).get("code").asText();
        signUp("friend", code);
        String kimId = candidateId("kim");
        String teamA = createTeam("A팀", kimId);
        String teamB = createTeam("B팀", candidateId("lee"));
        assertThat(data(get(SUPPORTERS + "/candidates").param("keyword", code), admin).get("content")).isEmpty();
        assertThat(firstRewardCount(teamA)).isEqualTo(1);

        assertThat(perform(json(patch(SUPPORTERS + "/teams/" + teamB), Map.of("addUserIds", List.of(kimId))), admin, 400)
                .toString()).contains("SUPPORTERS_MEMBER_ALREADY_ASSIGNED");
        call(patch(SUPPORTERS + "/teams/" + teamA), Map.of("removeUserIds", List.of(kimId)));
        call(patch(SUPPORTERS + "/teams/" + teamB), Map.of("name", "C팀", "addUserIds", List.of(kimId)));
        assertThat(firstRewardCount(teamA)).isZero();
        assertThat(firstRewardCount(teamB)).isEqualTo(1);

        perform(delete(SUPPORTERS + "/teams/" + teamB), admin, 200);
        perform(get(SUPPORTERS + "/teams/" + teamB), admin, 400);
        assertThat(data(get(SUPPORTERS + "/performance/members"), admin).get("content")).isEmpty();
        assertThat(candidateId("kim")).isEqualTo(kimId);
        assertThat(data(get("/api/v1/reward-code/me"), kim).get("code").asText()).isEqualTo(code);
        assertThat(discount(kim)).isEqualTo(1000);
    }

    private int firstRewardCount(String teamId) throws Exception {
        for (JsonNode team : data(get(SUPPORTERS + "/performance/teams"), admin).get("content")) {
            if (team.get("teamId").asText().equals(teamId)) {
                return team.get("firstRewardCount").asInt();
            }
        }
        throw new AssertionError("팀이 조회되지 않음: " + teamId);
    }

    private String createTeam(String name, String userId) throws Exception {
        return call(post(SUPPORTERS + "/teams"), Map.of("name", name, "userIds", List.of(userId))).get("teamId").asText();
    }

    private String candidateId(String keyword) throws Exception {
        return data(get(SUPPORTERS + "/candidates").param("keyword", keyword), admin).at("/content/0/userId").asText();
    }

    private String createPolicy(int discount) throws Exception {
        return call(post(POLICIES), Map.of("issuanceMode", "REPEATABLE", "terms", terms(discount))).get("policyId").asText();
    }

    private Map<String, Object> terms(int discount) {
        return Map.of("title", "할인 쿠폰", "discountType", "FIXED_AMOUNT", "discountValue", discount,
                "minimumOrderAmount", 5000, "validityType", "DAYS_AFTER_ISSUE", "validityDays", 7,
                "costBearer", "PLATFORM", "platformSharePercent", 100, "storeSharePercent", 0);
    }

    private int discount(String token) throws Exception {
        return data(get("/api/v1/coupon"), token).at("/coupons/0/discountValue").asInt();
    }

    private String signUp(String name, String referralCode) throws Exception {
        verifyEmail(name);
        perform(json(post("/api/v1/user/register"), signUpBody(name, referralCode)), null, 200);
        Long userId = entityManager.createQuery("select u.id from User u where u.email = :email", Long.class)
                .setParameter("email", email(name)).getSingleResult();
        return jwtService.createJwtToken(userId, UserRole.CUSTOMER).accessToken();
    }

    private void verifyEmail(String name) {
        tx(() -> entityManager.persist(new UserEmailDTO(email(name), "code", VerificationStatus.REGISTER).toUserEmail()));
    }

    private Map<String, Object> signUpBody(String name, String referralCode) {
        return Map.of("email", email(name), "password", "Qwer1234!!", "name", name, "phoneNumber", "01012341234",
                "authCode", "code", "userRole", "CUSTOMER", "signupSource", "REFERRAL",
                "referralCode", referralCode == null ? "" : referralCode);
    }

    private String email(String name) {
        return "admin-flow-" + name + "@example.com";
    }

    private MockHttpServletRequestBuilder registration() throws Exception {
        return json(post("/api/v1/reward-code/registrations"), Map.of("code", "WELCOME"));
    }

    private JsonNode call(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return data(json(request, body), admin);
    }

    private JsonNode data(MockHttpServletRequestBuilder request, String token) throws Exception {
        return perform(request, token, 200).get("data");
    }

    private JsonNode perform(MockHttpServletRequestBuilder request, String token, int expectedStatus) throws Exception {
        if (token != null) {
            request.header("Authorization", token);
        }
        var response = mockMvc.perform(request).andReturn().getResponse();
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertThat(response.getStatus()).as(body).isEqualTo(expectedStatus);
        return objectMapper.readTree(body);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
    }

    private void tx(Runnable action) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> action.run());
    }
}
