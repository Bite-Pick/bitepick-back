package com.magambell.server.coupon.app.service;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.common.exception.UnauthorizedException;
import com.magambell.server.coupon.app.port.in.CouponOrderQueryUseCase;
import com.magambell.server.coupon.app.port.in.dto.AvailableCouponDTO;
import com.magambell.server.coupon.app.port.in.dto.AvailableCouponPageDTO;
import com.magambell.server.coupon.app.port.in.dto.CouponQuoteDTO;
import com.magambell.server.coupon.app.port.in.request.AvailableCouponListServiceRequest;
import com.magambell.server.coupon.app.port.in.request.CouponQuoteServiceRequest;
import com.magambell.server.coupon.app.port.out.CouponOrderQueryPort;
import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.value.CouponDiscountResult;
import com.magambell.server.coupon.domain.value.CouponOrderAmount;
import com.magambell.server.goods.app.port.out.GoodsQueryPort;
import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.user.app.port.out.UserQueryPort;
import com.magambell.server.user.domain.enums.UserRole;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CouponOrderQueryService implements CouponOrderQueryUseCase {

    private final CouponOrderQueryPort couponOrderQueryPort;
    private final UserQueryPort userQueryPort;
    private final GoodsQueryPort goodsQueryPort;
    private final Clock clock;

    public CouponOrderQueryService(CouponOrderQueryPort couponOrderQueryPort, UserQueryPort userQueryPort,
                                   GoodsQueryPort goodsQueryPort, @Qualifier("couponClock") Clock clock) {
        this.couponOrderQueryPort = couponOrderQueryPort;
        this.userQueryPort = userQueryPort;
        this.goodsQueryPort = goodsQueryPort;
        this.clock = clock;
    }

    @Override
    public AvailableCouponPageDTO getAvailableCoupons(AvailableCouponListServiceRequest request, Long userId) {
        if (request == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_QUERY);
        }
        OrderContext context = getContext(userId, request.goodsId(), request.quantity());
        var page = couponOrderQueryPort.findApplicableCoupons(userId, context.orderAmount(), context.now(),
                        PageRequest.of(request.page() - 1, request.size()))
                .map(coupon -> new AvailableCouponDTO(MemberCouponDTO.from(coupon, context.now()),
                        coupon.quoteForOrder(context.orderAmount(), context.now())));
        return AvailableCouponPageDTO.from(request.goodsId(), request.quantity(), context.goods().getSalePrice(),
                context.orderAmount(), page);
    }

    @Override
    public CouponQuoteDTO getQuote(CouponQuoteServiceRequest request, Long userId) {
        if (request == null) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_QUERY);
        }
        OrderContext context = getContext(userId, request.goodsId(), request.quantity());
        CouponDiscountResult amounts;
        if (request.memberCouponId() == null) {
            amounts = CouponDiscountResult.withoutCoupon(context.orderAmount());
        } else {
            MemberCoupon coupon = couponOrderQueryPort.findOwnedCoupon(userId, request.memberCouponId());
            amounts = coupon.quoteForOrder(context.orderAmount(), context.now());
        }
        return new CouponQuoteDTO(request.goodsId(), request.quantity(), context.goods().getSalePrice(),
                request.memberCouponId(), amounts);
    }

    private OrderContext getContext(Long userId, Long goodsId, int quantity) {
        if (userId == null || userId <= 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_QUERY);
        }
        if (userQueryPort.findById(userId).getUserRole() != UserRole.CUSTOMER) {
            throw new UnauthorizedException(ErrorCode.COUPON_CUSTOMER_NO_ACCESS);
        }
        Goods goods = goodsQueryPort.findById(goodsId);
        int orderAmount = CouponOrderAmount.from(goods.getSalePrice(), quantity).value();
        return new OrderContext(goods, orderAmount, LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
    }

    private record OrderContext(Goods goods, int orderAmount, LocalDateTime now) {
    }
}
