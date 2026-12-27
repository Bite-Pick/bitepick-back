package com.magambell.server.payment.infra;

import com.magambell.server.common.exception.InternalServerException;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.payment.app.port.out.PortOnePort;
import java.util.HashMap;
import java.util.Map;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Slf4j
@RequiredArgsConstructor
@Component
public class PortOneClient implements PortOnePort {
    private static final String BASE_URL = "https://api.portone.io";
    private static final String PAYMENT_NOT_FOUND_TYPE = "PAYMENT_NOT_FOUND";

    private final WebClient webClient;

    @Value("${portone.secret.store-id}")
    private String storeId;

    @Value("${portone.secret.api-key}")
    private String apiSecret;

    @Value("${portone.request-timeout-seconds:65}")
    private long requestTimeoutSeconds = 65;


    @Override
    public PortOnePaymentResponse getPaymentById(final String paymentId) {
        String accessToken = getPortOneAccessToken();
        return webClient.get()
                .uri(BASE_URL + "/payments/{paymentId}", paymentId)
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .onStatus(
                        HttpStatusCode::isError,
                        this::toException
                )
                .bodyToMono(PortOnePaymentResponse.class)
                .block(Duration.ofSeconds(requestTimeoutSeconds));
    }

    @Override
    public void cancelPayment(final String paymentId, final Integer totalPrice, final String reason) {
        String accessToken = getPortOneAccessToken();

        Map<String, Object> cancelRequest = new HashMap<>();
        cancelRequest.put("amount", totalPrice);
        cancelRequest.put("reason", reason);

        webClient.post()
                .uri(BASE_URL + "/payments/{paymentId}/cancel", paymentId)
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", "\"full-cancel-" + paymentId + "\"")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cancelRequest)
                .retrieve()
                .onStatus(
                        HttpStatusCode::isError,
                        this::toException
                )
                .bodyToMono(Void.class)
                .block(Duration.ofSeconds(requestTimeoutSeconds));
    }

    /** 결제 시도 자체가 없는 경우만 PAYMENT_NOT_FOUND로 구분한다. 인증·장애 등 나머지는 결과를 알 수 없는 오류다. */
    private Mono<? extends Throwable> toException(final ClientResponse clientResponse) {
        return clientResponse.bodyToMono(String.class)
                .defaultIfEmpty("")
                .map(errorBody -> {
                    errorLog(clientResponse, errorBody);
                    if (clientResponse.statusCode().value() == HttpStatus.NOT_FOUND.value()
                            && errorBody.contains(PAYMENT_NOT_FOUND_TYPE)) {
                        return new NotFoundException(ErrorCode.PAYMENT_NOT_FOUND);
                    }
                    return new InternalServerException(ErrorCode.PAYMENT_PROVIDER_ERROR);
                });
    }

    private void errorLog(final ClientResponse clientResponse, final String errorBody) {
        log.warn("PortOne API 에러 발생: {} | Body: {}", clientResponse.statusCode(),
                errorBody);
    }

    private String getPortOneAccessToken() {
        String tokenUri = BASE_URL + "/login/api-secret";

        Map<String, String> body = Map.of("apiSecret", apiSecret);

        PortOneTokenResponse response = webClient.post()
                .uri(tokenUri)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(PortOneTokenResponse.class)
                .block(Duration.ofSeconds(requestTimeoutSeconds));

        if (response == null || response.accessToken() == null) {
            log.error("PortOne AccessToken 발급 실패: 응답이 null이거나 accessToken이 없음.");
            throw new InvalidRequestException(ErrorCode.INVALID_PORT_ONE_ACCESS_TOKEN);
        }

        return response.accessToken();
    }
}
