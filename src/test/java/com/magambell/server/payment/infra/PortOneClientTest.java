package com.magambell.server.payment.infra;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

class PortOneClientTest {
    @Test
    @DisplayName("전체 환불 요청은 V2 amount 필드와 반복 요청에 동일한 멱등 키를 전송한다")
    void sendsNetAmountAndStableIdempotencyKey() {
        List<ClientRequest> cancellations = new ArrayList<>();
        var webClient = WebClient.builder().exchangeFunction(request -> {
            if (request.url().getPath().equals("/login/api-secret")) {
                return Mono.just(ClientResponse.create(HttpStatus.OK)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .body("{\"accessToken\":\"test-token\"}").build());
            }
            cancellations.add(request);
            return Mono.just(ClientResponse.create(HttpStatus.OK).build());
        }).build();
        var client = new PortOneClient(webClient);
        ReflectionTestUtils.setField(client, "apiSecret", "test-secret");
        client.cancelPayment("ORDER_123456789012345", 10109, "고객님 주문 취소");
        client.cancelPayment("ORDER_123456789012345", 10109, "고객님 주문 취소");
        assertThat(cancellations).hasSize(2);
        for (ClientRequest request : cancellations) {
            assertThat(request.url().getPath()).isEqualTo("/payments/ORDER_123456789012345/cancel");
            assertThat(request.headers().getFirst("Idempotency-Key"))
                    .isEqualTo("\"full-cancel-ORDER_123456789012345\"");
            var sent = new MockClientHttpRequest(request.method(), request.url());
            request.writeTo(sent, ExchangeStrategies.withDefaults()).block();
            assertThat(sent.getBodyAsString().block()).contains("\"amount\":10109").doesNotContain("cancelAmount");
        }
    }
}
