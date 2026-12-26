package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.coupon.app.port.in.dto.AvailableCouponPageDTO;
import java.util.List;

public record AvailableCouponListResponse(Long goodsId, int quantity, int unitPrice, int orderAmount,
                                          List<AvailableCouponResponse> coupons, int page, int size,
                                          long totalElements, int totalPages, boolean hasNext) {

    public AvailableCouponListResponse {
        coupons = List.copyOf(coupons);
    }

    public static AvailableCouponListResponse from(AvailableCouponPageDTO dto) {
        return new AvailableCouponListResponse(dto.goodsId(), dto.quantity(), dto.unitPrice(), dto.orderAmount(),
                dto.coupons().stream().map(AvailableCouponResponse::from).toList(), dto.page(), dto.size(),
                dto.totalElements(), dto.totalPages(), dto.hasNext());
    }
}
