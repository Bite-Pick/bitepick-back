package com.magambell.server.coupon.adapter.out.persistence;

import com.magambell.server.coupon.app.port.in.dto.MemberCouponPageDTO;
import java.util.List;

public record MemberCouponListResponse(List<MemberCouponResponse> coupons, int page, int size,
                                        long totalElements, int totalPages, boolean hasNext) {

    public MemberCouponListResponse {
        coupons = List.copyOf(coupons);
    }

    public static MemberCouponListResponse from(MemberCouponPageDTO dto) {
        return new MemberCouponListResponse(dto.coupons().stream().map(MemberCouponResponse::from).toList(),
                dto.page(), dto.size(), dto.totalElements(), dto.totalPages(), dto.hasNext());
    }
}
