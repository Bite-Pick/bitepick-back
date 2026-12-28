package com.magambell.server.rewardcode.app.port.in;

public interface ReferralRegistrationUseCase {

    /**
     * 방금 가입한 고객이 입력한 친구 추천코드를 등록한다. 가입 이후에는 등록할 수 없으므로 회원가입 트랜잭션에서만 호출한다.
     * 등록할 수 없는 코드이면 예외가 발생하며 가입도 함께 되돌린다.
     */
    void registerAtSignup(Long registrantId, String code);
}
