package com.magambell.server.order.adapter;

import com.magambell.server.common.Response;
import com.magambell.server.common.security.CustomUserDetails;
import com.magambell.server.common.swagger.BaseResponse;
import com.magambell.server.order.adapter.in.web.CreateOrderRequest;
import com.magambell.server.order.adapter.in.web.CustomerOrderListRequest;
import com.magambell.server.order.adapter.in.web.OwnerOrderListRequest;
import com.magambell.server.order.adapter.in.web.RejectOrderRequest;
import com.magambell.server.order.adapter.out.persistence.CreateOrderResponse;
import com.magambell.server.order.adapter.out.persistence.OrderDetailResponse;
import com.magambell.server.order.adapter.out.persistence.OrderListResponse;
import com.magambell.server.order.adapter.out.persistence.OrderStoreListResponse;
import com.magambell.server.order.adapter.out.persistence.OrderStoreSalesSummaryResponse;
import com.magambell.server.order.app.port.in.OrderUseCase;
import com.magambell.server.order.app.port.out.response.CreateOrderResponseDTO;
import com.magambell.server.order.app.port.out.response.OrderDetailDTO;
import com.magambell.server.order.app.port.out.response.OrderListDTO;
import com.magambell.server.order.app.port.out.response.OrderStoreListDTO;
import com.magambell.server.order.app.port.out.response.OrderStoreSalesSummaryDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Order", description = "Order API")
@RequiredArgsConstructor
@RequestMapping("/api/v1/order")
@RestController
public class OrderController {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final OrderUseCase orderUseCase;

    @Operation(summary = "주문 등록", description = "totalPrice에는 쿠폰 할인 전 금액을 보냅니다. memberCouponId를 보내면 쿠폰을 예약하고, 응답의 totalAmount(할인 후 금액)로 결제를 요청합니다. 주문당 쿠폰은 한 장이며, 결제하지 않은 주문은 결제사 확인 후 자동 종료되고 쿠폰이 반환됩니다.")
    @ApiResponse(responseCode = "200", content = {
            @Content(schema = @Schema(implementation = CreateOrderResponse.class))})
    @PostMapping("")
    public Response<CreateOrderResponse> createOrder(
            @RequestBody @Validated final CreateOrderRequest request,
            @AuthenticationPrincipal final CustomUserDetails customUserDetails
    ) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        CreateOrderResponseDTO dto = orderUseCase.createOrder(request.toServiceRequest(), customUserDetails.userId(),
                now);
        return new Response<>(new CreateOrderResponse(dto.merchantUid(), dto.totalAmount()));
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "고객 주문내역", description = "totalPrice는 할인 전 금액, paymentAmount는 고객 결제 금액입니다. 쿠폰 도입 전 주문은 할인액이 0이고 두 금액이 같습니다. 결제하지 않고 취소한 주문은 목록에서 제외합니다.")
    @ApiResponse(responseCode = "200", content = {
            @Content(schema = @Schema(implementation = OrderListResponse.class))})
    @GetMapping("")
    public Response<OrderListResponse> getOrderList(
            @ModelAttribute @Validated final CustomerOrderListRequest request,
            @AuthenticationPrincipal final CustomUserDetails customUserDetails
    ) {
        List<OrderListDTO> orderList = orderUseCase.getOrderList(request.toService(), customUserDetails.userId());
        return new Response<>(new OrderListResponse(orderList));
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "고객 주문상세", description = "할인 내역과 환불 내역을 함께 제공합니다. refundStatus는 PENDING(처리 중), COMPLETED(완료)이며 환불 대상이 아니면 null입니다.")
    @ApiResponse(responseCode = "200", content = {
            @Content(schema = @Schema(implementation = OrderDetailResponse.class))})
    @GetMapping("/{orderId}")
    public Response<OrderDetailResponse> getOrderDetail(
            @PathVariable final Long orderId,
            @AuthenticationPrincipal final CustomUserDetails customUserDetails
    ) {
        OrderDetailDTO orderDetail = orderUseCase.getOrderDetail(orderId, customUserDetails.userId());
        return new Response<>(orderDetail.toResponse());
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "고객 주문 취소", description = "결제 전 주문은 결제사에서 미결제를 확인하면 바로 취소합니다. 결제한 주문은 결제 금액 전액의 환불을 확인한 뒤 취소하며 쿠폰을 복구합니다. 사용 기한이 지난 쿠폰은 만료 상태로 복구하고 기한을 연장하지 않습니다. 환불을 확인하지 못하면 오류를 반환하고 자동으로 다시 확인합니다.")
    @ApiResponse(responseCode = "200", content = {
            @Content(schema = @Schema(implementation = BaseResponse.class))})
    @PatchMapping("/cancel/{orderId}")
    public Response<BaseResponse> cancelOrder(
            @PathVariable final Long orderId,
            @AuthenticationPrincipal final CustomUserDetails customUserDetails
    ) {
        orderUseCase.cancelOrder(orderId, customUserDetails.userId());
        return new Response<>();
    }

    @PreAuthorize("hasRole('OWNER')")
    @Operation(summary = "사장님 주문내역", description = "totalPrice는 할인 전 금액입니다. 쿠폰 할인액을 플랫폼 부담액과 매장 부담액으로 나누어 제공합니다. 결제하지 않고 취소한 주문은 목록에서 제외합니다.")
    @ApiResponse(responseCode = "200", content = {
            @Content(schema = @Schema(implementation = OrderStoreListResponse.class))})
    @GetMapping("/store")
    public Response<OrderStoreListResponse> getOrderStoreList(
            @ModelAttribute @Validated final OwnerOrderListRequest request,
            @AuthenticationPrincipal final CustomUserDetails customUserDetails
    ) {
        List<OrderStoreListDTO> orderStoreList = orderUseCase.getOrderStoreList(request.toService(),
                customUserDetails.userId());
        return new Response<>(new OrderStoreListResponse(orderStoreList));
    }

    @PreAuthorize("hasRole('OWNER')")
    @Operation(
            summary = "사장님 매출 요약",
            description = "결제 완료 상태를 유지하는 주문의 전체 및 이번 달 매출을 조회합니다. "
                    + "totalAmount와 monthlyAmount는 쿠폰 할인 후 고객 결제 금액이며, 할인 전 금액과 부담 주체별 할인액은 totalDetail과 monthlyDetail로 제공합니다."
    )
    @ApiResponse(responseCode = "200", content = {
            @Content(schema = @Schema(implementation = OrderStoreSalesSummaryResponse.class))})
    @GetMapping("/store/sales/summary")
    public Response<OrderStoreSalesSummaryResponse> getStoreSalesSummary(
            @AuthenticationPrincipal final CustomUserDetails customUserDetails
    ) {
        LocalDateTime calculatedAt = LocalDateTime.now(SEOUL);
        OrderStoreSalesSummaryDTO summary = orderUseCase.getStoreSalesSummary(
                customUserDetails.userId(), calculatedAt);
        return new Response<>(summary.toResponse());
    }

    @PreAuthorize("hasRole('OWNER')")
    @Operation(summary = "사장님 주문 수락")
    @ApiResponse(responseCode = "200", content = {
            @Content(schema = @Schema(implementation = BaseResponse.class))})
    @PatchMapping("/approve/{orderId}")
    public Response<BaseResponse> approveOrder(
            @PathVariable final Long orderId,
            @AuthenticationPrincipal final CustomUserDetails customUserDetails
    ) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        orderUseCase.approveOrder(orderId, customUserDetails.userId(), now);
        return new Response<>();
    }

    @PreAuthorize("hasRole('OWNER')")
    @Operation(summary = "사장님 주문 거절")
    @ApiResponse(responseCode = "200", content = {
            @Content(schema = @Schema(implementation = BaseResponse.class))})
    @PatchMapping("/reject/{orderId}")
    public Response<BaseResponse> rejectOrder(
            @PathVariable final Long orderId,
            @RequestBody @Validated RejectOrderRequest request,
            @AuthenticationPrincipal final CustomUserDetails customUserDetails
    ) {
        orderUseCase.rejectOrder(request.toService(orderId, customUserDetails.userId()));
        return new Response<>();
    }

    @PreAuthorize("hasRole('OWNER')")
    @Operation(summary = "사장님 주문 픽업 완료")
    @ApiResponse(responseCode = "200", content = {
            @Content(schema = @Schema(implementation = BaseResponse.class))})
    @PatchMapping("/completed/{orderId}")
    public Response<BaseResponse> completedOrder(
            @PathVariable final Long orderId,
            @AuthenticationPrincipal final CustomUserDetails customUserDetails
    ) {
        orderUseCase.completedOrder(orderId, customUserDetails.userId());
        return new Response<>();
    }
}
