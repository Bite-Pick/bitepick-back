package com.magambell.server.order.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.magambell.server.auth.app.service.JwtService;
import com.magambell.server.common.security.SecurityConfig;
import com.magambell.server.order.app.port.in.OrderUseCase;
import com.magambell.server.order.app.port.in.request.CreateOrderServiceRequest;
import com.magambell.server.order.app.port.out.response.CreateOrderResponseDTO;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(OrderController.class)
@ActiveProfiles("test")
@Import(SecurityConfig.class)
class OrderCreationControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean private OrderUseCase orderUseCase;
    @MockBean private JwtService jwtService;

    @BeforeEach
    void setUp() {
        given(jwtService.isValidJwtToken("Bearer test")).willReturn(true);
        given(jwtService.getJwtUserId("Bearer test")).willReturn(42L);
        given(jwtService.getJwtUserRole("Bearer test")).willReturn(UserRole.CUSTOMER);
    }

    @Test
    @DisplayName("기존 쿠폰 ID 없는 요청과 기존 응답 형식을 유지한다")
    void acceptsLegacyRequest() throws Exception {
        given(orderUseCase.createOrder(any(), eq(42L), any(LocalDateTime.class)))
                .willReturn(new CreateOrderResponseDTO("ORDER_123", 10000));
        var body = baseRequest();
        mockMvc.perform(post("/api/v1/order").header("Authorization", "Bearer test")
                        .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.merchantUid").value("ORDER_123"))
                .andExpect(jsonPath("$.data.totalAmount").value(10000));
        var captor = ArgumentCaptor.forClass(CreateOrderServiceRequest.class);
        verify(orderUseCase).createOrder(captor.capture(), eq(42L), any(LocalDateTime.class));
        assertThat(captor.getValue().memberCouponId()).isNull();
        assertThat(captor.getValue().totalPrice()).isEqualTo(10000);
    }

    @Test
    @DisplayName("선택 쿠폰 ID와 할인 전 주문액을 전달하고 할인 후 최종 결제액을 반환한다")
    void acceptsCouponAndReturnsFinalPaymentAmount() throws Exception {
        given(orderUseCase.createOrder(any(), eq(42L), any(LocalDateTime.class)))
                .willReturn(new CreateOrderResponseDTO("ORDER_123", 9000));
        var body = baseRequest().put("memberCouponId", 456);
        mockMvc.perform(post("/api/v1/order").header("Authorization", "Bearer test")
                        .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalAmount").value(9000));
        var captor = ArgumentCaptor.forClass(CreateOrderServiceRequest.class);
        verify(orderUseCase).createOrder(captor.capture(), eq(42L), any(LocalDateTime.class));
        assertThat(captor.getValue().memberCouponId()).isEqualTo(456L);
        assertThat(captor.getValue().totalPrice()).isEqualTo(10000);
    }

    @ParameterizedTest
    @CsvSource({"quantity,0", "quantity,null", "totalPrice,-1", "totalPrice,null", "goodsId,null",
            "memberCouponId,0", "memberCouponId,-1"})
    @DisplayName("잘못된 주문·쿠폰 입력은 서비스 호출 전에 거부한다")
    void rejectsInvalidRequests(String field, String value) throws Exception {
        var body = baseRequest();
        if (value.equals("null")) {
            body.putNull(field);
        } else {
            body.put(field, Integer.parseInt(value));
        }
        mockMvc.perform(post("/api/v1/order").header("Authorization", "Bearer test")
                        .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(orderUseCase);
    }

    private com.fasterxml.jackson.databind.node.ObjectNode baseRequest() {
        return objectMapper.createObjectNode().put("goodsId", 11).put("quantity", 2)
                .put("totalPrice", 10000).put("pickupTime", "2026-01-01T05:00:00");
    }
}
