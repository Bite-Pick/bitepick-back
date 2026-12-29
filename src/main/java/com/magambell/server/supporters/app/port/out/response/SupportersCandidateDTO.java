package com.magambell.server.supporters.app.port.out.response;

/** 아직 개인 추천코드를 발급받지 않은 고객이면 personalCode는 null이다. */
public record SupportersCandidateDTO(Long userId, String name, String nickName, String email, String personalCode) {
}
