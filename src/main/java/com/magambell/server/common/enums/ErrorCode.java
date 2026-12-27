package com.magambell.server.common.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    DUPLICATE_EMAIL("중복된 이메일 입니다."),
    DUPLICATE_STORE("매장이 이미 존재합니다."),
    DUPLICATE_NICKNAME("중복된 닉네임 입니다."),
    DUPLICATE_GOODS("이미 등록된 바이트백입니다."),
    DUPLICATE_REVIEW("이미 등록된 리뷰입니다."),
    DUPLICATE_REVIEW_REPLY("이미 등록된 리뷰 답글입니다."),
    DUPLICATE_FAVORITE("이미 즐겨찾기한 매장입니다."),
    DUPLICATE_NOTIFICATION_STORE("이미 알림 받기로한 매장입니다."),
    DUPLICATE_OPEN_REGION_REQUEST("이미 오픈 요청된 지역입니다."),

    USER_VALID_PASSWORD("비밀번호는 8~16자리의 영문 대문자와 소문자, 특수문자 숫자의 조합이어야 합니다."),
    USER_VALID_EMAIL("유효한 이메일 주소가 아닙니다."),
    USER_VALID_PHONE("휴대폰 번호는 하이픈이 없어야 하며, 10자리 또는 11자리 숫자여야 합니다."),
    USER_ROLE_NOT_ASSIGNABLE("해당 역할은 사용자에게 할당할 수 없습니다."),
    STORE_VALID_IMAGE("이미지를 등록해 주세요."),
    BANNER_VALID_IMAGE("배너를 등록해 주세요."),
    INVALID_ONLY_NUMBER("숫자만 입력해 주세요."),
    TIME_VALID("판매 시작 시간은 종료 시간보다 빨라야합니다."),
    INVALID_NICK_NAME("닉네임을 입력해 주세요."),
    INVALID_USER_ROLE("사용자 유형을 선택해 주세요."),
    INVALID_PHONE_NUMBER("휴대폰 번호를 입력해 주세요."),
    INVALID_SIGNUP_SOURCE("가입 경로를 선택해 주세요."),
    INVALID_SIGNUP_SOURCE_DETAIL("가입 경로 상세 내용을 올바르게 입력해 주세요."),
    STOCK_NOT_ENOUGH("재고가 부족합니다."),
    STOCK_INVALID_QUANTITY("수량은 0보다 커야 합니다."),
    INVALID_PICKUP_TIME("유효하지 않은 픽업 시간입니다."),
    INVALID_NOW_TIME_PICKUP_TIME("픽업 시간이 지났습니다."),
    INVALID_TOTAL_PRICE("결제 금액이 올바르지 않습니다."),
    INVALID_COUPON_POLICY("쿠폰 정책의 설정이 올바르지 않습니다."),
    INVALID_MEMBER_COUPON("회원 쿠폰의 발급 정보가 올바르지 않습니다."),
    COUPON_CUSTOMER_ONLY("쿠폰은 활성 상태의 고객 회원에게만 발급할 수 있습니다."),
    COUPON_POLICY_NOT_FOUND("쿠폰 정책을 찾을 수 없습니다."),
    COUPON_POLICY_VERSION_NOT_FOUND("쿠폰 정책 버전을 찾을 수 없습니다."),
    COUPON_ISSUANCE_DISABLED("신규 발급이 중단된 쿠폰입니다."),
    COUPON_OUTSIDE_ISSUANCE_PERIOD("쿠폰 발급 가능 기간이 아닙니다."),
    COUPON_ALREADY_EXPIRED("사용 기한이 지난 쿠폰은 발급할 수 없습니다."),
    COUPON_ALREADY_ISSUED("이미 발급받은 쿠폰입니다."),
    REWARD_COUPON_POLICY_NOT_REPEATABLE("보상에는 반복 발급이 가능한 쿠폰 정책만 사용할 수 있습니다."),
    COUPON_ISSUE_REQUEST_CONFLICT("동일한 지급 요청으로 다른 쿠폰 정책을 사용할 수 없습니다."),
    INVALID_COUPON_QUERY("쿠폰 조회 조건이 올바르지 않습니다."),
    COUPON_CUSTOMER_NO_ACCESS("쿠폰은 고객 회원만 조회할 수 있습니다."),
    MEMBER_COUPON_NOT_FOUND("보유 쿠폰을 찾을 수 없습니다."),
    COUPON_NOT_AVAILABLE("현재 사용할 수 없는 쿠폰입니다."),
    COUPON_MINIMUM_ORDER_AMOUNT_NOT_MET("쿠폰의 최소 주문 금액을 충족하지 않습니다."),
    COUPON_NOT_APPLICABLE("해당 주문에 적용할 수 없는 쿠폰입니다."),
    INVALID_ORDER_REQUEST("주문 요청 정보가 올바르지 않습니다."),
    INVALID_COUPON_RESERVATION("쿠폰 예약 정보가 올바르지 않습니다."),
    COUPON_RESERVATION_CUSTOMER_ONLY("쿠폰은 활성 고객 회원만 사용할 수 있습니다."),
    INVALID_REWARD_CODE("코드 형식이 올바르지 않습니다."),
    REWARD_CODE_INACTIVE("사용이 중단된 코드입니다."),
    REWARD_CODE_OUTSIDE_PERIOD("코드를 등록할 수 있는 기간이 아닙니다."),
    INVALID_REFERRAL_REWARD_SETTING("친구 추천 혜택 설정이 올바르지 않습니다."),
    INVALID_CODE_REGISTRATION("코드 등록 정보가 올바르지 않습니다."),
    SELF_REFERRAL_NOT_ALLOWED("본인의 추천코드는 등록할 수 없습니다."),
    INVALID_REWARD_GRANT("보상 지급 정보가 올바르지 않습니다."),
    INVALID_CARD_NAME("카드를 선택해 주세요."),
    INVALID_EASY_PAY_PROVIDER("간편 결제 수단을 선택해 주세요."),
    INVALID_GOODS_OWNER("잘못된 접근입니다."),
    INVALID_STORE_OWNER("잘못된 접근입니다."),
    INVALID_PAYMENT_STATUS("사용하지 않는 값 입니다."),
    INVALID_REVIEW_RATING("아쉬워요, 적당해요, 좋아요, 최고예요 중 선택해 주세요."),
    INVALID_REVIEW_REPLY_CONTENT("답글은 1자 이상 500자 이하로 작성해 주세요."),
    INVALID_REJECT_REASON("선택할 수 없는 주문 거절 사유입니다."),
    INVALID_CURSOR("유효하지 않은 커서입니다."),

    INVALID_PORT_ONE_ACCESS_TOKEN("토큰 발급 실패"),
    INVALID_PAYMENT_STATUS_PAID("결제가 완료되지 않았습니다."),
    INVALID_PAYMENT_STATUS_CANCEL("결제가 취소되지 않았습니다."),
    INVALID_PAYMENT_STATUS_FAILED("결제가 실패하지 않았습니다."),
    PAYMENT_PROVIDER_ERROR("결제사 요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요."),
    LATE_PAYMENT_REFUNDED("이미 종료된 주문이라 결제 금액을 환불했습니다. 다시 주문해 주세요."),
    INVALID_REFUND_REQUEST("환불 요청 정보가 올바르지 않습니다."),
    REFUND_NOT_CONFIRMED("전체 결제 취소가 확인되지 않았습니다. 잠시 후 다시 시도해 주세요."),
    ORDER_CANCELLATION_PENDING("취소 요청을 처리 중인 주문은 승인할 수 없습니다."),
    INVALID_ORDER_STATUS_COMPLETED("주문이 완료되지 않았습니다."),
    INVALID_ORDER_STATUS("요청할 수 없는 주문 상태입니다."),

    APP_UPDATE_REQUIRED("앱 업데이트가 필요합니다."),
    APP_UPDATE_RECOMMENDED("앱 업데이트를 권장합니다."),

    ORDER_ALREADY_ACCEPTED("주문이 이미 승인됐습니다."),
    ORDER_ALREADY_REJECTED("주문이 이미 거절됐습니다."),
    ORDER_NOT_APPROVED("주문이 승인되지 않았습니다."),

    TOTAL_PRICE_NOT_EQUALS("결제 금액이 일치하지 않습니다."),
    PAYMENT_ALREADY_PROCESSED("이미 처리된 결제입니다."),
    PAYMENT_NOT_ALREADY_PROCESSED("결제 완료 처리가 안된 결제입니다."),

    USER_CUSTOMER_NO_ACCESS("사장님만 접근되는 메뉴입니다."),
    ORDER_NO_ACCESS("해당 주문에 접근할 권한이 없습니다."),

    USER_EMAIL_AUTH_CODE_NOT_EQUALS("인증번호가 일치하지 않습니다."),

    USER_EMAIL_NOT_FOUND("인증을 하지 않았습니다."),
    USER_NOT_FOUND("계정이 존재하지 않았습니다."),
    OAUTH_KAKAO_USER_NOT_FOUND("카카오 사용자 정보를 찾을 수 없습니다."),
    OAUTH_GOOGLE_USER_NOT_FOUND("구글 사용자 정보를 찾을 수 없습니다."),
    OAUTH_NAVER_USER_NOT_FOUND("네이버 사용자 정보를 찾을 수 없습니다."),
    OAUTH_APPLE_USER_NOT_FOUND("애플 사용자 정보를 찾을 수 없습니다."),
    BANK_NOT_FOUND("은행정보를 찾을 수 없습니다."),
    STORE_NOT_FOUND("매장 정보를 찾을 수 없습니다."),
    GOODS_NOT_FOUND("바이트백을 찾을 수 없습니다."),
    ORDER_NOT_FOUND("주문을 찾을 수 없습니다."),
    PAYMENT_NOT_FOUND("주문을 찾을 수 없습니다."),
    STOCK_NOT_FOUND("재고를 찾을 수 없습니다."),
    EMAIL_NOT_FOUND("이메일을 찾을 수 없습니다."),
    FAVORITE_NOT_FOUND("즐겨찾기한 매장을 찾을 수 없습니다."),
    FCM_NOT_FOUND("알림 설정한 매장을 찾을 수 없습니다."),
    REVIEW_NOT_FOUND("리뷰를 찾을 수 없습니다."),
    REVIEW_REPLY_NOT_FOUND("리뷰 답글을 찾을 수 없습니다."),
    BANNER_NOT_FOUND("배너가 존재하지 않았습니다."),
    NOT_FOUND_REGION("지역 정보를 찾을 수 없습니다."),


    JWT_VERIFY_EXPIRED("인증정보가 만료 됐습니다."),
    JWT_VALIDATE_ERROR("유효한 인증정보가 아닙니다."),
    JWT_TOKEN_EMPTY("토큰값이 존재하지 않습니다."),
    ACCESS_DENIED("해당 요청에 대한 권한이 없습니다."),

    FIREBASE_INIT_FAILED("Firebase 초기화에 실패했습니다."),
    FIREBASE_SEND_FAILED("Firebase 메세지 발송에 실패했습니다."),
    OAUTH_APPLE_PARSE_FAILED("사용자 정보를 가져오는데 실패했습니다."),

    REVIEW_ALREADY_REPORTED("이미 신고한 리뷰입니다."),

    ;

    
    private final String message;
}
