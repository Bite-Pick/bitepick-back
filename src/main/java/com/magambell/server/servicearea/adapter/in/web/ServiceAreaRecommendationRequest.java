package com.magambell.server.servicearea.adapter.in.web;

import com.magambell.server.servicearea.app.port.in.request.ServiceAreaRecommendationServiceRequest;
import com.magambell.server.servicearea.domain.enums.ServiceAreaRecommendationMode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record ServiceAreaRecommendationRequest(
        @Schema(description = "마지막 지도 검색 범위 중심 위도", example = "37.28",
                minimum = "-90", maximum = "90", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "위도를 입력해 주세요.")
        @DecimalMin(value = "-90", message = "위도는 -90 이상 90 이하여야 합니다.")
        @DecimalMax(value = "90", message = "위도는 -90 이상 90 이하여야 합니다.")
        Double latitude,

        @Schema(description = "마지막 지도 검색 범위 중심 경도", example = "127.04",
                minimum = "-180", maximum = "180", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "경도를 입력해 주세요.")
        @DecimalMin(value = "-180", message = "경도는 -180 이상 180 이하여야 합니다.")
        @DecimalMax(value = "180", message = "경도는 -180 이상 180 이하여야 합니다.")
        Double longitude,

        @Schema(description = "추천 모드. 생략 시 NEARBY이며 OTHER는 마지막 검색 범위 좌표 4개가 필요합니다.",
                defaultValue = "NEARBY", example = "OTHER")
        ServiceAreaRecommendationMode mode,

        @Schema(description = "마지막 지도 검색 범위의 남서쪽 위도. OTHER 모드에서 필수",
                example = "37.27", minimum = "-90", maximum = "90")
        @DecimalMin(value = "-90", message = "남서쪽 위도는 -90 이상 90 이하여야 합니다.")
        @DecimalMax(value = "90", message = "남서쪽 위도는 -90 이상 90 이하여야 합니다.")
        Double swLatitude,

        @Schema(description = "마지막 지도 검색 범위의 남서쪽 경도. OTHER 모드에서 필수",
                example = "127.03", minimum = "-180", maximum = "180")
        @DecimalMin(value = "-180", message = "남서쪽 경도는 -180 이상 180 이하여야 합니다.")
        @DecimalMax(value = "180", message = "남서쪽 경도는 -180 이상 180 이하여야 합니다.")
        Double swLongitude,

        @Schema(description = "마지막 지도 검색 범위의 북동쪽 위도. OTHER 모드에서 필수",
                example = "37.29", minimum = "-90", maximum = "90")
        @DecimalMin(value = "-90", message = "북동쪽 위도는 -90 이상 90 이하여야 합니다.")
        @DecimalMax(value = "90", message = "북동쪽 위도는 -90 이상 90 이하여야 합니다.")
        Double neLatitude,

        @Schema(description = "마지막 지도 검색 범위의 북동쪽 경도. OTHER 모드에서 필수",
                example = "127.05", minimum = "-180", maximum = "180")
        @DecimalMin(value = "-180", message = "북동쪽 경도는 -180 이상 180 이하여야 합니다.")
        @DecimalMax(value = "180", message = "북동쪽 경도는 -180 이상 180 이하여야 합니다.")
        Double neLongitude
) {
    public ServiceAreaRecommendationRequest {
        mode = mode != null ? mode : ServiceAreaRecommendationMode.NEARBY;
    }

    @Schema(hidden = true)
    @AssertTrue(message = "OTHER 모드에서는 남서쪽과 북동쪽 위도·경도를 모두 입력해 주세요.")
    public boolean isOtherBoundsPresent() {
        return mode != ServiceAreaRecommendationMode.OTHER || hasCompleteBounds();
    }

    @Schema(hidden = true)
    @AssertTrue(message = "남서쪽 위도·경도는 각각 북동쪽 위도·경도 이하여야 합니다.")
    public boolean isOtherBoundsOrdered() {
        return mode != ServiceAreaRecommendationMode.OTHER || !hasCompleteBounds()
                || (swLatitude <= neLatitude && swLongitude <= neLongitude);
    }

    private boolean hasCompleteBounds() {
        return swLatitude != null && swLongitude != null && neLatitude != null && neLongitude != null;
    }

    public ServiceAreaRecommendationServiceRequest toService() {
        return new ServiceAreaRecommendationServiceRequest(latitude, longitude, mode,
                swLatitude, swLongitude, neLatitude, neLongitude);
    }
}
