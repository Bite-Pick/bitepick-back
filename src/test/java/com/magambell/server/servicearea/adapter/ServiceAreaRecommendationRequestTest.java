package com.magambell.server.servicearea.adapter;

import com.magambell.server.common.exception.ExceptionResolver;
import com.magambell.server.servicearea.app.port.in.ServiceAreaRecommendationUseCase;
import com.magambell.server.servicearea.app.port.in.request.ServiceAreaRecommendationServiceRequest;
import com.magambell.server.servicearea.app.port.out.response.ServiceAreaRecommendationResponse;
import com.magambell.server.servicearea.domain.enums.ServiceAreaRecommendationMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ServiceAreaRecommendationRequestTest {

    private ServiceAreaRecommendationUseCase useCase;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        useCase = mock(ServiceAreaRecommendationUseCase.class);
        given(useCase.recommendServiceAreas(any()))
                .willReturn(new ServiceAreaRecommendationResponse(List.of()));
        mockMvc = MockMvcBuilders.standaloneSetup(new ServiceAreaRecommendationController(useCase))
                .setControllerAdvice(new ExceptionResolver())
                .build();
    }

    @Test
    @DisplayName("모드를 생략한 기존 요청은 범위 없이 NEARBY로 전달된다")
    void defaultsToNearby() throws Exception {
        mockMvc.perform(request()).andExpect(status().isOk());

        var captor = ArgumentCaptor.forClass(ServiceAreaRecommendationServiceRequest.class);
        verify(useCase).recommendServiceAreas(captor.capture());
        assertThat(captor.getValue()).isEqualTo(new ServiceAreaRecommendationServiceRequest(
                37.28, 127.04, ServiceAreaRecommendationMode.NEARBY, null, null, null, null));
    }

    @Test
    @DisplayName("NEARBY 모드는 검색 범위 없이 요청할 수 있다")
    void acceptsNearbyWithoutBounds() throws Exception {
        mockMvc.perform(request().param("mode", "NEARBY"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("OTHER 모드와 검색 범위를 입력 Port에 전달한다")
    void forwardsOtherBounds() throws Exception {
        mockMvc.perform(request().params(otherParameters())).andExpect(status().isOk());

        verify(useCase).recommendServiceAreas(new ServiceAreaRecommendationServiceRequest(
                37.28, 127.04, ServiceAreaRecommendationMode.OTHER, 37.27, 127.03, 37.29, 127.05));
    }

    @Test
    @DisplayName("남서와 북동 좌표가 같아도 유효한 범위로 허용한다")
    void acceptsEqualCorners() throws Exception {
        MultiValueMap<String, String> parameters = otherParameters();
        parameters.set("neLatitude", "37.27");
        parameters.set("neLongitude", "127.03");

        mockMvc.perform(request().params(parameters)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"swLatitude", "swLongitude", "neLatitude", "neLongitude"})
    @DisplayName("OTHER 모드에서 범위 좌표가 하나라도 빠지면 400을 반환한다")
    void rejectsMissingBound(String missingParameter) throws Exception {
        MultiValueMap<String, String> parameters = otherParameters();
        parameters.remove(missingParameter);

        mockMvc.perform(request().params(parameters))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(useCase);
    }

    @Test
    @DisplayName("OTHER 모드에서 범위 전체가 빠지면 400을 반환한다")
    void rejectsOtherWithoutBounds() throws Exception {
        mockMvc.perform(request().param("mode", "OTHER"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(useCase);
    }

    @ParameterizedTest
    @CsvSource({
            "swLatitude, -90.1", "swLatitude, 90.1",
            "neLatitude, -90.1", "neLatitude, 90.1",
            "swLongitude, -180.1", "swLongitude, 180.1",
            "neLongitude, -180.1", "neLongitude, 180.1",
            "swLatitude, NaN", "swLongitude, NaN", "neLatitude, NaN", "neLongitude, NaN",
            "swLatitude, Infinity", "swLongitude, -Infinity", "neLatitude, -Infinity", "neLongitude, Infinity",
            "swLatitude, invalid", "swLongitude, invalid", "neLatitude, invalid", "neLongitude, invalid",
            "swLatitude, ''", "swLongitude, ''", "neLatitude, ''", "neLongitude, ''",
            "swLatitude, 37.30", "swLongitude, 127.06"
    })
    @DisplayName("잘못된 범위 좌표와 역전된 남서·북동 범위는 400을 반환한다")
    void rejectsInvalidBounds(String parameter, String value) throws Exception {
        MultiValueMap<String, String> parameters = otherParameters();
        parameters.set(parameter, value);

        mockMvc.perform(request().params(parameters))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(useCase);
    }

    @ParameterizedTest
    @CsvSource({"-90, -180, 90, 180", "-90, -180, -90, -180", "90, 180, 90, 180"})
    @DisplayName("OTHER 검색 범위는 유효 위·경도의 최솟값과 최댓값을 허용한다")
    void acceptsBoundsAtCoordinateLimits(String swLatitude, String swLongitude,
                                       String neLatitude, String neLongitude) throws Exception {
        MultiValueMap<String, String> parameters = otherParameters();
        parameters.set("swLatitude", swLatitude);
        parameters.set("swLongitude", swLongitude);
        parameters.set("neLatitude", neLatitude);
        parameters.set("neLongitude", neLongitude);

        mockMvc.perform(request().params(parameters)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("정의되지 않은 추천 모드는 400을 반환한다")
    void rejectsUnknownMode() throws Exception {
        mockMvc.perform(request().param("mode", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(useCase);
    }

    private MockHttpServletRequestBuilder request() {
        return get("/api/v1/store/map/service-areas")
                .param("latitude", "37.28")
                .param("longitude", "127.04");
    }

    private MultiValueMap<String, String> otherParameters() {
        MultiValueMap<String, String> parameters = new LinkedMultiValueMap<>();
        parameters.set("mode", "OTHER");
        parameters.set("swLatitude", "37.27");
        parameters.set("swLongitude", "127.03");
        parameters.set("neLatitude", "37.29");
        parameters.set("neLongitude", "127.05");
        return parameters;
    }
}
