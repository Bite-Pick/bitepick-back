package com.magambell.server.coupon.app.port.in.dto;

import java.util.List;
import org.springframework.data.domain.Page;

public record AvailableCouponPageDTO(Long goodsId, int quantity, int unitPrice, int orderAmount,
                                      List<AvailableCouponDTO> coupons, int page, int size,
                                      long totalElements, int totalPages, boolean hasNext) {

    public AvailableCouponPageDTO {
        coupons = List.copyOf(coupons);
    }

    public static AvailableCouponPageDTO from(Long goodsId, int quantity, int unitPrice, int orderAmount,
                                               Page<AvailableCouponDTO> page) {
        return new AvailableCouponPageDTO(goodsId, quantity, unitPrice, orderAmount, page.getContent(),
                page.getNumber() + 1, page.getSize(), page.getTotalElements(), page.getTotalPages(), page.hasNext());
    }
}
