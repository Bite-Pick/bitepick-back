package com.magambell.server.order.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.magambell.server.common.Response;
import com.magambell.server.order.adapter.out.persistence.OrderListResponse;
import com.magambell.server.order.app.port.out.response.OrderListDTO;
import com.magambell.server.order.domain.enums.OrderStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import org.springframework.test.context.ActiveProfiles;

@JsonTest
@ActiveProfiles("test")
class OrderListResponseJsonTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 19, 3, 0);
    private static final LocalDateTime PICKUP_TIME = LocalDateTime.of(2026, 12, 19, 5, 0);

    @Autowired
    private ObjectMapper objectMapper;

    @DisplayName("주문 목록의 UTC 완료 시각만 한국 시간과 오프셋으로 응답하며 날짜 경계도 변환한다")
    @ParameterizedTest
    @CsvSource({
            "2026-12-19T06:00:00, 2026-12-19T15:00:00+09:00",
            "2026-12-19T18:30:00, 2026-12-20T03:30:00+09:00",
            "2026-12-31T18:00:00, 2027-01-01T03:00:00+09:00"
    })
    void returnsCompletedAtInSeoulOnly(final String utcTime, final String expected) throws Exception {
        LocalDateTime utcCompletedAt = LocalDateTime.parse(utcTime);
        OrderListDTO dto = createDto(utcCompletedAt);

        JsonNode item = serializeItem(dto);

        assertThat(item.get("completedAt").asText()).isEqualTo(expected);
        assertThat(LocalDateTime.parse(item.get("createdAt").asText())).isEqualTo(CREATED_AT);
        assertThat(LocalDateTime.parse(item.get("pickupTime").asText())).isEqualTo(PICKUP_TIME);
        assertThat(dto.completedAt()).isEqualTo(utcCompletedAt);
        // DTO 재사용이나 반복 직렬화로 값이 누적 변환되지 않는다.
        assertThat(serializeItem(dto).get("completedAt").asText()).isEqualTo(expected);
        assertThat(item.get("orderId").asText()).isEqualTo("123");
        assertThat(item.get("discount").asInt()).isEqualTo(10);
        assertThat(item.get("totalPrice").asInt()).isEqualTo(9000);
        assertThat(item.get("couponDiscountAmount").asInt()).isEqualTo(1000);
        assertThat(item.get("paymentAmount").asInt()).isEqualTo(8000);
        assertThat(item.get("goodsList").get(0).get("orderGoodsId").asText()).isEqualTo("456");
    }

    @DisplayName("기존 완료 주문의 완료 시각은 JSON에서도 null을 유지한다")
    @Test
    void preservesNullCompletedAt() throws Exception {
        JsonNode item = serializeItem(createDto(null));

        assertThat(item.has("completedAt")).isTrue();
        assertThat(item.get("completedAt").isNull()).isTrue();
    }

    private JsonNode serializeItem(final OrderListDTO dto) throws Exception {
        Response<OrderListResponse> response = new Response<>(new OrderListResponse(List.of(dto)));
        return objectMapper.readTree(objectMapper.writeValueAsString(response))
                .get("data").get("orderListDTOList").get(0);
    }

    private OrderListDTO createDto(final LocalDateTime completedAt) {
        return new OrderListDTO(123L, OrderStatus.COMPLETED, CREATED_AT, completedAt, "메모",
                789L, "매장", Set.of(), List.of(new OrderListDTO.OrderGoodsInfo(456L, "상품", 1, 9000)),
                Set.of(), null, null, 37.5, 127.0, PICKUP_TIME, "주소", 10, false, 9000, 1000, 8000);
    }
}
