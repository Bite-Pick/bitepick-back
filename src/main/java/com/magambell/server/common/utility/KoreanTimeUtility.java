package com.magambell.server.common.utility;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** UTC로 저장한 시각과 API에서 사용하는 한국 시간을 변환한다. null은 그대로 반환한다. */
public final class KoreanTimeUtility {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private KoreanTimeUtility() {
    }

    public static OffsetDateTime fromUtc(final LocalDateTime utc) {
        return utc == null ? null : utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(KOREA).toOffsetDateTime();
    }

    /** createdAt처럼 서버 기본 시간대로 기록한 시각을 변환한다. */
    public static OffsetDateTime fromServerTime(final LocalDateTime serverTime) {
        return serverTime == null ? null
                : serverTime.atZone(ZoneId.systemDefault()).withZoneSameInstant(KOREA).toOffsetDateTime();
    }

    public static LocalDateTime toUtc(final OffsetDateTime time) {
        return time == null ? null : time.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    public static LocalDateTime startOfDayUtc(final LocalDate koreanDate) {
        return koreanDate == null ? null : toUtc(koreanDate.atStartOfDay(KOREA).toOffsetDateTime());
    }
}
