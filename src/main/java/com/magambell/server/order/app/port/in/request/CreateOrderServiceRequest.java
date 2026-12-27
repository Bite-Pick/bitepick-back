package com.magambell.server.order.app.port.in.request;

import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.order.app.port.in.dto.CreateOrderDTO;
import com.magambell.server.user.domain.entity.User;
import java.time.LocalDateTime;

public record CreateOrderServiceRequest(
        Long goodsId,
        Integer quantity,
        Integer totalPrice,
        LocalDateTime pickupTime,
        String memo,
        Long memberCouponId
) {
    public CreateOrderServiceRequest {
        if (goodsId == null || goodsId <= 0 || quantity == null || quantity <= 0
                || totalPrice == null || totalPrice < 0 || pickupTime == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_ORDER_REQUEST);
        }
        if (memberCouponId != null && memberCouponId <= 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_RESERVATION);
        }
    }

    public CreateOrderServiceRequest(Long goodsId, Integer quantity, Integer totalPrice, LocalDateTime pickupTime, String memo) {
        this(goodsId, quantity, totalPrice, pickupTime, memo, null);
    }

    public CreateOrderDTO toDTO(final User user, final Goods goods) {
        return new CreateOrderDTO(user, goods, quantity, totalPrice, pickupTime, memo);
    }

    public CreateOrderDTO toDTO(final User user, final Goods goods, final int calculatedTotalPrice) {
        return new CreateOrderDTO(user, goods, quantity, calculatedTotalPrice, pickupTime, memo);
    }
}
