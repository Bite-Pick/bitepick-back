package com.magambell.server.rewardcode.adapter;

import static com.magambell.server.coupon.domain.CouponTestFixture.terms;
import static com.magambell.server.coupon.domain.CouponTestFixture.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.magambell.server.auth.app.service.JwtService;
import com.magambell.server.coupon.app.port.in.CouponPolicyUseCase;
import com.magambell.server.coupon.app.port.in.request.CreateCouponPolicyServiceRequest;
import com.magambell.server.coupon.domain.enums.CouponIssuanceMode;
import com.magambell.server.coupon.domain.enums.CouponValidityType;
import com.magambell.server.goods.app.port.in.dto.RegisterGoodsDTO;
import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.goods.domain.enums.SaleStatus;
import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.payment.app.port.out.PortOnePort;
import com.magambell.server.payment.domain.enums.PaymentStatus;
import com.magambell.server.payment.infra.PortOnePaymentResponse;
import com.magambell.server.rewardcode.domain.entity.ReferralRewardSetting;
import com.magambell.server.rewardcode.domain.entity.RewardCode;
import com.magambell.server.rewardcode.domain.value.RewardCodeText;
import com.magambell.server.store.app.port.in.dto.RegisterStoreDTO;
import com.magambell.server.store.domain.entity.Store;
import com.magambell.server.store.domain.enums.Approved;
import com.magambell.server.store.domain.enums.Bank;
import com.magambell.server.user.app.port.in.dto.UserEmailDTO;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.enums.VerificationStatus;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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

/** 가입·코드 등록·주문·픽업 완료·환불을 실제 HTTP API로 연결해 검증한다. 결제사와 알림만 대체한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RewardCodeFlowIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Autowired private CouponPolicyUseCase policyUseCase;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockBean private PortOnePort portOnePort;
    @MockBean private NotificationUseCase notificationUseCase;

    private String ownerToken;
    private String adminToken;
    private Goods goods;

    @BeforeEach
    void setUp() {
        User owner = user("flow-owner", UserRole.OWNER);
        User admin = user("flow-admin", UserRole.ADMIN);
        Long registrationPolicy = createPolicy(1000);
        Long firstOrderPolicy = createPolicy(500);
        Long promotionPolicy = createPolicy(700);
        tx(() -> {
            entityManager.persist(owner);
            entityManager.persist(admin);
            Store store = new RegisterStoreDTO("테스트 매장", "서울", 37.5, 127.0, "대표", "01012345678", "123123",
                    Bank.KB국민, "123456", List.of(), Approved.APPROVED, owner, null, null).toEntity();
            owner.addStore(store);
            entityManager.persist(store);
            goods = Goods.create(new RegisterGoodsDTO("바이트백", LocalDate.now().atTime(10, 0), LocalDate.now().atTime(18, 0),
                    100, 10000, 50, 5000, store, List.of()));
            store.addGoods(goods);
            entityManager.persist(goods);
            goods.editByAdmin(goods.getName(), goods.getStartTime(), goods.getEndTime(), 10000, 50, 5000, null, SaleStatus.ON);
            entityManager.persist(ReferralRewardSetting.builder().versionNumber(1).enabled(true)
                    .registrationInviterPolicyId(registrationPolicy).registrationRegistrantPolicyId(registrationPolicy)
                    .firstOrderInviterPolicyId(firstOrderPolicy).build());
            entityManager.persist(RewardCode.promotion(new RewardCodeText("WELCOME"), promotionPolicy, null, null, 1));
        });
        ownerToken = jwtService.createJwtToken(owner.getId(), UserRole.OWNER).accessToken();
        adminToken = jwtService.createJwtToken(admin.getId(), UserRole.ADMIN).accessToken();
    }

    @AfterEach
    void cleanCommittedFixtures() {
        tx(() -> List.of("SupportersMember", "SupportersTeam", "RewardGrant", "Referral", "CodeRegistration", "RewardCode", "ReferralRewardSetting", "PaymentRefund",
                        "CouponHistory", "Payment", "OrderGoods", "Order", "MemberCoupon", "CouponPolicyVersion", "CouponPolicy",
                        "StockHistory", "Stock", "Goods", "Store", "RefreshToken", "UserEmail", "User")
                .forEach(name -> entityManager.createQuery("delete from " + name).executeUpdate()));
    }

    @Test
    @DisplayName("추천받아 가입한 친구의 첫 주문이 완료되면 추천인이 2차 쿠폰을 받고, 환불되면 사용할 수 없게 된다")
    void completesReferralFlow() throws Exception {
        String inviter = signUp("inviter", null);
        String code = data(get("/api/v1/reward-code/me"), inviter).get("code").asText();
        String friend = signUp("friend", code.toLowerCase());
        assertThat(discounts(inviter)).containsExactly(1000);
        assertThat(discounts(friend)).containsExactly(1000);

        // 추천 실적이 생긴 뒤 서포터즈로 등록해도 이전 실적이 집계된다.
        String inviterId = data(get("/api/v1/admin/supporters/candidates").param("keyword", code), adminToken)
                .at("/content/0/userId").asText();
        data(json(post("/api/v1/admin/supporters/teams"), Map.of("name", "A팀", "userIds", List.of(inviterId))), adminToken);
        assertPerformance(1, 0);

        // 가입 보상으로 받은 쿠폰을 첫 주문에 사용한다.
        // 앱처럼 응답으로 받은 문자열 ID를 그대로 주문에 사용한다.
        String couponId = coupons(friend).get(0).get("memberCouponId").textValue();
        String merchantUid = data(json(post("/api/v1/order"), Map.of("goodsId", goods.getId(), "quantity", 1, "totalPrice", 5000,
                "pickupTime", LocalDate.now().plusDays(1) + "T12:00:00", "memberCouponId", couponId)), friend)
                .get("merchantUid").asText();
        String orderId = merchantUid.substring("ORDER_".length());
        paymentResult(merchantUid, PaymentStatus.PAID, "Paid");
        perform(patch("/api/v1/order/approve/" + orderId), ownerToken, 200);
        assertThat(discounts(inviter)).containsExactly(1000);
        perform(patch("/api/v1/order/completed/" + orderId), ownerToken, 200);
        assertThat(discounts(inviter)).containsExactlyInAnyOrder(1000, 500);
        assertPerformance(1, 1);
        assertThat(coupons(friend).get(0).get("status").asText()).isEqualTo("USED");

        paymentResult(merchantUid, PaymentStatus.CANCELLED, "Cancelled");
        assertThat(discounts(inviter)).containsExactly(1000);
        assertThat(coupons(friend).get(0).get("status").asText()).isEqualTo("AVAILABLE");
        // 환불로 회수한 보상도 지급 횟수에는 남는다.
        assertPerformance(1, 1);
    }

    @Test
    @DisplayName("사용할 수 없는 추천코드로는 가입되지 않고, 같은 인증번호로 코드 없이 다시 가입할 수 있다")
    void rejectsSignupWithInvalidReferralCode() throws Exception {
        verifyEmail("friend");
        JsonNode rejected = perform(json(post("/api/v1/user/register"), signUpBody("friend", "NONE2222")), null, 400);
        assertThat(rejected.toString()).contains("REWARD_CODE_NOT_FOUND");
        assertThat(count("User")).isEqualTo(2);

        perform(json(post("/api/v1/user/register"), signUpBody("friend", null)), null, 200);
        assertThat(count("User")).isEqualTo(3);
    }

    @Test
    @DisplayName("바이트픽 코드는 재요청에 같은 결과를 주고, 소진된 뒤 다른 고객의 등록은 거부한다")
    void registersPromotionCodeThroughApi() throws Exception {
        String first = signUp("first", null);
        String second = signUp("second", null);
        String personalCode = data(get("/api/v1/reward-code/me"), first).get("code").asText();

        JsonNode registered = data(registration("welcome"), first);
        JsonNode retried = data(registration("WELCOME"), first);

        assertThat(registered.get("newlyRegistered").asBoolean()).isTrue();
        assertThat(retried.get("newlyRegistered").asBoolean()).isFalse();
        assertThat(retried.get("registrationId")).isEqualTo(registered.get("registrationId"));
        assertThat(retried.at("/coupon/memberCouponId")).isEqualTo(registered.at("/coupon/memberCouponId"));
        assertThat(discounts(first)).containsExactly(700);
        assertThat(perform(registration("WELCOME"), second, 400).toString()).contains("REWARD_CODE_LIMIT_REACHED");
        assertThat(perform(registration(personalCode), second, 400).toString()).contains("REFERRAL_SIGNUP_ONLY");
        assertThat(coupons(second)).isEmpty();
    }

    @Test
    @DisplayName("여러 친구가 한 추천코드로 동시에 가입해도 친구마다 보상을 한 번씩 지급한다")
    void signsUpConcurrentFriends() throws Exception {
        String inviter = signUp("inviter", null);
        String code = data(get("/api/v1/reward-code/me"), inviter).get("code").asText();
        List<String> names = List.of("friend1", "friend2", "friend3", "friend4");
        names.forEach(this::verifyEmail);

        CyclicBarrier barrier = new CyclicBarrier(names.size());
        try (var executor = Executors.newFixedThreadPool(names.size())) {
            List<Future<JsonNode>> futures = new ArrayList<>();
            for (String name : names) {
                futures.add(executor.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    return perform(json(post("/api/v1/user/register"), signUpBody(name, code)), null, 200);
                }));
            }
            for (var future : futures) {
                future.get(20, TimeUnit.SECONDS);
            }
        }

        assertThat(count("Referral")).isEqualTo(4);
        assertThat(coupons(inviter)).hasSize(4);
        assertThat(count("MemberCoupon")).isEqualTo(8);
    }

    private void assertPerformance(int first, int second) throws Exception {
        for (String target : List.of("members", "teams")) {
            JsonNode performance = data(get("/api/v1/admin/supporters/performance/" + target), adminToken).at("/content/0");
            assertThat(performance.get("firstRewardCount").asInt()).isEqualTo(first);
            assertThat(performance.get("secondRewardCount").asInt()).isEqualTo(second);
        }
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
        Map<String, Object> body = new HashMap<>(Map.of("email", email(name), "password", "Qwer1234!!", "name", name,
                "phoneNumber", "01012341234", "authCode", "code", "userRole", "CUSTOMER", "signupSource", "REFERRAL"));
        if (referralCode != null) {
            body.put("referralCode", referralCode);
        }
        return body;
    }

    private String email(String name) {
        return "flow-" + name + "@example.com";
    }

    private MockHttpServletRequestBuilder registration(String code) throws Exception {
        return json(post("/api/v1/reward-code/registrations"), Map.of("code", code));
    }

    private void paymentResult(String merchantUid, PaymentStatus status, String eventType) throws Exception {
        when(portOnePort.getPaymentById(anyString())).thenReturn(new PortOnePaymentResponse(merchantUid, "tx", "store", status,
                OffsetDateTime.now(), new PortOnePaymentResponse.Method("card", null, null),
                new PortOnePaymentResponse.Amount(4000, status == PaymentStatus.CANCELLED ? 4000 : 0)));
        perform(json(post("/api/v1/payment/webhook"), Map.of("type", "Transaction." + eventType,
                "data", Map.of("paymentId", merchantUid))), null, 200);
    }

    private List<Integer> discounts(String token) throws Exception {
        List<Integer> values = new ArrayList<>();
        coupons(token).forEach(coupon -> values.add(coupon.get("discountValue").asInt()));
        return values;
    }

    private JsonNode coupons(String token) throws Exception {
        return data(get("/api/v1/coupon"), token).get("coupons");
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

    private Long createPolicy(int discount) {
        return policyUseCase.createPolicy(new CreateCouponPolicyServiceRequest(CouponIssuanceMode.REPEATABLE,
                terms().discountValue(discount).validityType(CouponValidityType.DAYS_AFTER_ISSUE).fixedExpiryDate(null)
                        .validityDays(7).issuanceStartsAt(null).issuanceEndsAt(null).build())).policyId();
    }

    private long count(String entity) {
        return entityManager.createQuery("select count(e) from " + entity + " e", Long.class).getSingleResult();
    }

    private void tx(Runnable action) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> action.run());
    }
}
