package com.magambell.server.payment.adapter;

import com.magambell.server.common.Response;
import com.magambell.server.common.swagger.BaseResponse;
import com.magambell.server.payment.adapter.in.web.PaymentRedirectPaidRequest;
import com.magambell.server.payment.adapter.in.web.PortOneWebhookRequest;
import com.magambell.server.payment.app.port.in.PaymentUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Tag(name = "Payment", description = "Payment API")
@RequiredArgsConstructor
@RequestMapping("/api/v1/payment")
@RestController
public class PaymentController {

    private final PaymentUseCase paymentUseCase;

    @Operation(summary = "portone 리다이렉트 방식 - 결제완료", description = "이미 종료된 주문이 뒤늦게 결제되면 주문을 되살리지 않고 전액 환불하며 LATE_PAYMENT_REFUNDED 오류를 반환합니다. 이 경우 새로 주문해야 합니다.")
    @ApiResponse(responseCode = "200", content = {@Content(schema = @Schema(implementation = BaseResponse.class))})
    @PostMapping("/complete")
    public Response<BaseResponse> redirectComplete(
            @RequestBody @Validated final PaymentRedirectPaidRequest request) {
        log.info("========================================");
        log.info("PortOne Redirect 결제 완료 수신 - paymentId: {}", request.paymentId());
        log.info("========================================");
        
        paymentUseCase.redirectPaid(request.toServiceRequest());
        return new Response<>();
    }

    @Operation(summary = "portone 웹훅 방식 - 결제완료", description = "결제사에서 결제 상태와 금액을 다시 조회해 반영합니다. 같은 결과가 반복 도착해도 한 번만 처리하며, 종료된 주문의 결제 성공은 자동 환불합니다.")
    @ApiResponse(responseCode = "200", content = {@Content(schema = @Schema(implementation = BaseResponse.class))})
    @PostMapping("/webhook")
    public Response<BaseResponse> webhook(
            @RequestBody @Validated final PortOneWebhookRequest request) {
        log.info("========================================");
        log.info("PortOne Webhook 수신 - type: {}, timestamp: {}", request.type(), request.timestamp());
        log.info("Request Body: {}", request);
        log.info("========================================");
        
        if (request.type().startsWith("Transaction.")) {
            paymentUseCase.webhook(request.toServiceRequest());
        }
        return new Response<>();
    }
}
