package com.magambell.server.rewardcode.app.port.in;

public interface SignupRewardUseCase {

    /**
     * 회원가입 트랜잭션에서 고객의 개인 추천코드를 발급하고, 입력한 친구 추천코드가 있으면 등록한다.
     * 친구 코드를 입력하지 않으면 null 또는 빈 문자열을 전달한다. 등록할 수 없는 코드이면 가입도 함께 되돌린다.
     */
    void completeSignup(Long userId, String referralCode);
}
