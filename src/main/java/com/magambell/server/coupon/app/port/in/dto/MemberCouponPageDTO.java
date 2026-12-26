package com.magambell.server.coupon.app.port.in.dto;

import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import java.util.List;
import org.springframework.data.domain.Page;

public record MemberCouponPageDTO(List<MemberCouponDTO> coupons, int page, int size,
                                   long totalElements, int totalPages, boolean hasNext) {

    public MemberCouponPageDTO {
        coupons = List.copyOf(coupons);
    }

    public static MemberCouponPageDTO from(Page<MemberCouponDTO> page) {
        return new MemberCouponPageDTO(page.getContent(), page.getNumber() + 1, page.getSize(),
                page.getTotalElements(), page.getTotalPages(), page.hasNext());
    }
}
