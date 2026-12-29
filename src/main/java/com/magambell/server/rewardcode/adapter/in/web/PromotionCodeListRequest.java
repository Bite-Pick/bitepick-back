package com.magambell.server.rewardcode.adapter.in.web;

import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.common.utility.KoreanTimeUtility;
import com.magambell.server.rewardcode.app.port.in.request.PromotionCodeListServiceRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

public record PromotionCodeListRequest(
        @Schema(description = "1부터 시작하는 페이지 번호. 생략 시 1", example = "1")
        @Positive(message = "페이지 번호는 1 이상이어야 합니다.")
        Integer page,
        @Schema(description = "페이지 크기. 생략 시 20, 최대 100", example = "20")
        @Positive(message = "페이지 크기는 1 이상이어야 합니다.")
        @Max(value = 100, message = "페이지 크기는 100 이하여야 합니다.")
        Integer size,
        @Schema(description = "코드에 포함된 검색어. 대소문자를 구분하지 않음")
        String keyword,
        @Schema(description = "활성 여부. 생략 시 전체")
        Boolean active,
        Long couponPolicyId,
        @Schema(description = "이 한국 날짜 이후에 등록할 수 있는 코드", example = "2027-01-01")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate fromDate,
        @Schema(description = "이 한국 날짜 이전에 등록이 시작되는 코드. fromDate와 함께 쓰면 등록 기간이 하루라도 겹치는 코드를 찾는다.", example = "2027-01-31")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate toDate
) {
    public PromotionCodeListRequest {
        page = page == null ? 1 : page;
        size = size == null ? 20 : size;
    }

    public PromotionCodeListServiceRequest toService() {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new InvalidRequestException(ErrorCode.INVALID_SEARCH_PERIOD);
        }
        return new PromotionCodeListServiceRequest(page, size, keyword == null || keyword.isBlank() ? null : keyword.strip(),
                active, couponPolicyId, KoreanTimeUtility.startOfDayUtc(fromDate),
                toDate == null ? null : KoreanTimeUtility.startOfDayUtc(toDate.plusDays(1)));
    }
}
