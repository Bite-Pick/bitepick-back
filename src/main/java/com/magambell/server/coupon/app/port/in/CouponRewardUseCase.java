package com.magambell.server.coupon.app.port.in;

import com.magambell.server.coupon.app.port.in.dto.CouponPolicyDTO;
import com.magambell.server.coupon.app.port.in.dto.RewardCouponDTO;
import com.magambell.server.coupon.app.port.in.request.IssueRewardCouponServiceRequest;
import com.magambell.server.coupon.app.port.in.request.RevokeRewardCouponServiceRequest;
import com.magambell.server.coupon.app.port.out.response.MemberCouponDTO;
import java.util.List;

/** 추천·프로모션 보상으로 쿠폰을 지급한다. 지급 사유마다 추가 발급하므로 REPEATABLE 정책만 사용할 수 있다. */
public interface CouponRewardUseCase {

    /** 지금 지급할 수 있는 정책의 최신 버전을 반환한다. 중단·기간 외·만료 정책이면 예외가 발생한다. */
    CouponPolicyDTO getIssuablePolicy(Long policyId);

    /**
     * 나중에 지급할 보상에 연결할 수 있는 정책인지 확인한다. getIssuablePolicy와 달리 발급 기간이 아직 시작되지 않은
     * 정책도 허용한다.
     */
    void validateLinkable(Long policyId);

    /** 지정한 정책 버전으로 모두 지급한다. 하나라도 지급할 수 없으면 예외로 호출자 트랜잭션 전체를 되돌린다. */
    List<RewardCouponDTO> issueRewards(List<IssueRewardCouponServiceRequest> requests);

    /**
     * 과거에 약속한 정책 버전으로 지급한다. 이후의 발급 중단·발급 기간 종료는 적용하지 않는다.
     * 탈퇴 회원과 이미 만료된 쿠폰은 지급하지 않고 결과로 알리므로 나머지 대상은 계속 지급된다.
     */
    List<RewardCouponDTO> issuePromisedRewards(List<IssueRewardCouponServiceRequest> requests);

    /** 지급 근거가 취소된 쿠폰을 회수한다. 주문에 사용 중인 쿠폰은 그 주문이 취소될 때 회수한다. */
    void revokeRewards(List<RevokeRewardCouponServiceRequest> requests);

    MemberCouponDTO getRewardCoupon(Long userId, Long memberCouponId);
}
