package com.magambell.server.rewardcode.domain.value;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.regex.Pattern;

/** 저장·조회에 함께 쓰는 코드 형식. 앞뒤 공백을 제거하고 대문자로 통일하므로 대소문자를 구분하지 않는다. */
public record RewardCodeText(String value) {

    public static final int PERSONAL_LENGTH = 8;
    // 헷갈리기 쉬운 0·O·1·I·L은 자동 생성에서 제외한다.
    private static final String PERSONAL_CHARACTERS = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final Pattern FORMAT = Pattern.compile("[A-Z0-9]{4,20}");
    private static final SecureRandom RANDOM = new SecureRandom();

    public RewardCodeText {
        value = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!FORMAT.matcher(value).matches()) {
            throw new InvalidRequestException(ErrorCode.INVALID_REWARD_CODE);
        }
    }

    public static RewardCodeText randomPersonal() {
        StringBuilder code = new StringBuilder(PERSONAL_LENGTH);
        for (int i = 0; i < PERSONAL_LENGTH; i++) {
            code.append(PERSONAL_CHARACTERS.charAt(RANDOM.nextInt(PERSONAL_CHARACTERS.length())));
        }
        return new RewardCodeText(code.toString());
    }
}
