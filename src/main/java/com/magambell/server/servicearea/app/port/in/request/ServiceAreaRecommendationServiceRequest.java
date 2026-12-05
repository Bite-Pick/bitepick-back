package com.magambell.server.servicearea.app.port.in.request;

import com.magambell.server.servicearea.domain.enums.ServiceAreaRecommendationMode;

public record ServiceAreaRecommendationServiceRequest(
        double latitude,
        double longitude,
        ServiceAreaRecommendationMode mode,
        Double swLatitude,
        Double swLongitude,
        Double neLatitude,
        Double neLongitude
) {
}
