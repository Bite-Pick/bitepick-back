package com.magambell.server.servicearea.adapter;

import com.magambell.server.servicearea.domain.entity.ServiceArea;
import com.magambell.server.servicearea.domain.repository.ServiceAreaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ServiceAreaRecommendationControllerTest {

    private static final String PATH = "/api/v1/store/map/service-areas";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ServiceAreaRepository serviceAreaRepository;

    @BeforeEach
    void setUp() {
        serviceAreaRepository.deleteAllInBatch();
    }

    @Test
    @DisplayName("기존 서비스 지역 목록 API는 활성 지역 전체와 기존 응답 필드를 유지한다")
    void preservesExistingServiceAreaList() throws Exception {
        serviceAreaRepository.saveAllAndFlush(List.of(
                area("지역 1", 37.0, 127.0, true),
                area("지역 2", 37.1, 127.1, true),
                area("지역 3", 37.2, 127.2, true),
                area("지역 4", 37.3, 127.3, true),
                area("비활성 지역", 37.4, 127.4, false)));

        mockMvc.perform(get("/api/v1/service-areas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(4)))
                .andExpect(jsonPath("$.data[0].id").isNumber())
                .andExpect(jsonPath("$.data[0].label").isString())
                .andExpect(jsonPath("$.data[0].name").isString())
                .andExpect(jsonPath("$.data[0].latitude").isNumber())
                .andExpect(jsonPath("$.data[0].longitude").isNumber());
    }

    @Test
    @DisplayName("비로그인 요청에서 활성 지역을 거리와 ID 순으로 최대 3개 반환한다")
    void recommendsNearestEnabledAreas() throws Exception {
        ServiceArea firstTie = area("동일 거리 1", 37.3, 127.0, true);
        ServiceArea secondTie = area("동일 거리 2", 37.3, 127.0, true);
        ServiceArea nearest = area("가장 가까운 지역", 37.0, 127.0, true);
        serviceAreaRepository.saveAllAndFlush(List.of(
                area("먼 지역", 38.0, 127.0, true),
                firstTie, secondTie, nearest,
                area("비활성 지역", 37.0, 127.0, false)));

        mockMvc.perform(get(PATH).param("latitude", "37").param("longitude", "127"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.data.serviceAreas", hasSize(3)))
                .andExpect(jsonPath("$.data.serviceAreas[0].id").value(nearest.getId()))
                .andExpect(jsonPath("$.data.serviceAreas[0].name").value("가장 가까운 지역"))
                .andExpect(jsonPath("$.data.serviceAreas[0].latitude").value(37.0))
                .andExpect(jsonPath("$.data.serviceAreas[0].longitude").value(127.0))
                .andExpect(jsonPath("$.data.serviceAreas[1].id").value(firstTie.getId()))
                .andExpect(jsonPath("$.data.serviceAreas[2].id").value(secondTie.getId()));
    }

    @Test
    @DisplayName("OTHER는 지도 내부와 모든 경계 지역을 제외한 뒤 거리·ID순으로 3개를 채운다")
    void excludesVisibleAreasBeforeLimitingResults() throws Exception {
        ServiceArea firstTie = area("동일 거리 1", 37.0, 127.11, true);
        ServiceArea secondTie = area("동일 거리 2", 37.0, 127.11, true);
        ServiceArea third = area("세 번째 지역", 37.2, 127.0, true);
        serviceAreaRepository.saveAllAndFlush(List.of(
                area("내부", 37.0, 127.0, true),
                area("남쪽 경계", 36.9, 127.0, true),
                area("북쪽 경계", 37.1, 127.0, true),
                area("서쪽 경계", 37.0, 126.9, true),
                area("동쪽 경계", 37.0, 127.1, true),
                area("남서 모서리", 36.9, 126.9, true),
                area("북서 모서리", 37.1, 126.9, true),
                area("남동 모서리", 36.9, 127.1, true),
                area("북동 모서리", 37.1, 127.1, true),
                firstTie, secondTie, third,
                area("먼 지역", 37.3, 127.0, true),
                area("범위 밖 비활성 지역", 37.0, 127.101, false)));

        mockMvc.perform(get(PATH).param("latitude", "37").param("longitude", "127")
                        .param("mode", "OTHER")
                        .param("swLatitude", "36.9").param("swLongitude", "126.9")
                        .param("neLatitude", "37.1").param("neLongitude", "127.1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceAreas", hasSize(3)))
                .andExpect(jsonPath("$.data.serviceAreas[0].id").value(firstTie.getId()))
                .andExpect(jsonPath("$.data.serviceAreas[1].id").value(secondTie.getId()))
                .andExpect(jsonPath("$.data.serviceAreas[2].id").value(third.getId()));
    }

    @ParameterizedTest
    @CsvSource({"NEARBY, 1", "OTHER, 0"})
    @DisplayName("동일한 검색 범위에서도 NEARBY는 내부 지역을 유지하고 OTHER는 모두 제외한다")
    void appliesBoundsOnlyToOtherMode(String mode, int expectedCount) throws Exception {
        serviceAreaRepository.saveAndFlush(area("현재 지역", 37.0, 127.0, true));

        mockMvc.perform(get(PATH).param("latitude", "37").param("longitude", "127")
                        .param("mode", mode)
                        .param("swLatitude", "36.9").param("swLongitude", "126.9")
                        .param("neLatitude", "37.1").param("neLongitude", "127.1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceAreas", hasSize(expectedCount)));
    }

    @Test
    @DisplayName("남서·북동 좌표가 같은 점 범위에서도 경계에 있는 지역을 제외한다")
    void excludesAreaInPointBounds() throws Exception {
        serviceAreaRepository.saveAndFlush(area("현재 지역", 37.0, 127.0, true));

        mockMvc.perform(get(PATH).param("latitude", "37").param("longitude", "127")
                        .param("mode", "OTHER")
                        .param("swLatitude", "37").param("swLongitude", "127")
                        .param("neLatitude", "37").param("neLongitude", "127"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceAreas", hasSize(0)));
    }

    @Test
    @DisplayName("모드 생략과 명시적 NEARBY는 범위 전달 여부와 관계없이 동일한 추천을 반환한다")
    void preservesLegacyRecommendationWithNearbyMode() throws Exception {
        serviceAreaRepository.saveAllAndFlush(List.of(
                area("범위 내부", 37.0, 127.0, true),
                area("범위 외부", 37.2, 127.0, true)));

        String legacyResponse = mockMvc.perform(get(PATH)
                        .param("latitude", "37").param("longitude", "127"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceAreas", hasSize(2)))
                .andReturn().getResponse().getContentAsString();

        mockMvc.perform(get(PATH).param("latitude", "37").param("longitude", "127")
                        .param("mode", "NEARBY"))
                .andExpect(status().isOk())
                .andExpect(content().string(legacyResponse));

        mockMvc.perform(get(PATH).param("latitude", "37").param("longitude", "127")
                        .param("mode", "NEARBY")
                        .param("swLatitude", "36.9").param("swLongitude", "126.9")
                        .param("neLatitude", "37.1").param("neLongitude", "127.1"))
                .andExpect(status().isOk())
                .andExpect(content().string(legacyResponse));
    }

    @ParameterizedTest
    @CsvSource({
            "36.899999, 127.0", "37.100001, 127.0",
            "37.0, 126.899999", "37.0, 127.100001"
    })
    @DisplayName("OTHER는 지도 네 변의 바로 바깥 지역을 추천 후보로 유지한다")
    void keepsAreasJustOutsideBounds(double latitude, double longitude) throws Exception {
        ServiceArea outside = area("경계 바깥 지역", latitude, longitude, true);
        serviceAreaRepository.saveAndFlush(outside);

        mockMvc.perform(otherRequest())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceAreas", hasSize(1)))
                .andExpect(jsonPath("$.data.serviceAreas[0].id").value(outside.getId()));
    }

    @Test
    @DisplayName("OTHER에서 남은 활성 후보가 2개면 두 지역만 거리순으로 반환한다")
    void returnsFewerThanThreeRemainingAreas() throws Exception {
        ServiceArea nearer = area("가까운 외부 지역", 37.2, 127.0, true);
        ServiceArea farther = area("먼 외부 지역", 37.3, 127.0, true);
        serviceAreaRepository.saveAllAndFlush(List.of(
                farther, nearer,
                area("내부 지역", 37.0, 127.0, true),
                area("비활성 외부 지역", 37.11, 127.0, false)));

        mockMvc.perform(otherRequest())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceAreas", hasSize(2)))
                .andExpect(jsonPath("$.data.serviceAreas[0].id").value(nearer.getId()))
                .andExpect(jsonPath("$.data.serviceAreas[1].id").value(farther.getId()));
    }

    @Test
    @DisplayName("넓은 검색 범위가 모든 서비스 지역을 포함하면 OTHER는 빈 목록을 반환한다")
    void returnsEmptyWhenAllAreasAreVisible() throws Exception {
        serviceAreaRepository.saveAllAndFlush(List.of(
                area("서울", 37.5159, 127.0196, true),
                area("수원", 37.28294, 127.04589, true),
                area("천안", 36.83677, 127.16927, true)));

        mockMvc.perform(get(PATH).param("latitude", "36").param("longitude", "127.5")
                        .param("mode", "OTHER")
                        .param("swLatitude", "33").param("swLongitude", "124")
                        .param("neLatitude", "39").param("neLongitude", "131"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceAreas", hasSize(0)));
    }

    @Test
    @DisplayName("OTHER는 제외 후 남은 지역을 요청 중심 좌표 기준으로 정렬한다")
    void sortsByRequestedCenterAfterExclusion() throws Exception {
        ServiceArea nearer = area("중심에서 가까운 북쪽", 37.11, 127.0, true);
        ServiceArea farther = area("중심에서 먼 남쪽", 36.89, 127.0, true);
        serviceAreaRepository.saveAllAndFlush(List.of(farther, nearer));

        mockMvc.perform(get(PATH).param("latitude", "37.09").param("longitude", "127")
                        .param("mode", "OTHER")
                        .param("swLatitude", "36.9").param("swLongitude", "126.9")
                        .param("neLatitude", "37.1").param("neLongitude", "127.1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceAreas[0].id").value(nearer.getId()))
                .andExpect(jsonPath("$.data.serviceAreas[1].id").value(farther.getId()));
    }

    @Test
    @DisplayName("활성 지역이 없으면 빈 목록을 반환한다")
    void returnsEmptyWhenNoEnabledAreas() throws Exception {
        serviceAreaRepository.saveAndFlush(area("비활성 지역", 37.0, 127.0, false));

        mockMvc.perform(get(PATH).param("latitude", "37").param("longitude", "127"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceAreas", hasSize(0)));
    }

    @Test
    @DisplayName("고위도에서는 경도 2도 차이가 위도 1도 차이보다 가까울 수 있다")
    void accountsForLatitudeInDistance() throws Exception {
        serviceAreaRepository.saveAllAndFlush(List.of(
                area("북쪽 지역", 81.0, 0.0, true),
                area("동쪽 지역", 80.0, 2.0, true)));

        mockMvc.perform(get(PATH).param("latitude", "80").param("longitude", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceAreas", hasSize(2)))
                .andExpect(jsonPath("$.data.serviceAreas[0].name").value("동쪽 지역"));
    }

    @Test
    @DisplayName("날짜 변경선을 사이에 둔 지역의 거리를 계산한다")
    void calculatesDistanceAcrossDateLine() throws Exception {
        serviceAreaRepository.saveAllAndFlush(List.of(
                area("먼 지역", 0.0, 175.0, true),
                area("가까운 지역", 0.0, -179.0, true)));

        mockMvc.perform(get(PATH).param("latitude", "0").param("longitude", "179"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceAreas[0].name").value("가까운 지역"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"latitude", "longitude"})
    @DisplayName("필수 좌표가 누락되면 400을 반환한다")
    void rejectsMissingCoordinate(String providedParameter) throws Exception {
        mockMvc.perform(get(PATH).param(providedParameter, "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @ParameterizedTest
    @CsvSource({
            "-90.1, 0", "90.1, 0", "0, -180.1", "0, 180.1",
            "NaN, 0", "0, NaN", "Infinity, 0", "0, -Infinity",
            "invalid, 0", "0, invalid"
    })
    @DisplayName("범위를 벗어나거나 숫자 형식이 잘못된 좌표는 400을 반환한다")
    void rejectsInvalidCoordinates(String latitude, String longitude) throws Exception {
        mockMvc.perform(get(PATH).param("latitude", latitude).param("longitude", longitude))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @ParameterizedTest
    @CsvSource({"-90, -180", "90, 180", "0, 0"})
    @DisplayName("위도와 경도의 유효 범위 경계값을 허용한다")
    void acceptsCoordinateBoundaries(String latitude, String longitude) throws Exception {
        mockMvc.perform(get(PATH).param("latitude", latitude).param("longitude", longitude))
                .andExpect(status().isOk());
    }

    private ServiceArea area(String name, double latitude, double longitude, boolean active) {
        return ServiceArea.create(name, name, latitude, longitude, active);
    }

    private MockHttpServletRequestBuilder otherRequest() {
        return get(PATH).param("latitude", "37").param("longitude", "127")
                .param("swLatitude", "36.9").param("swLongitude", "126.9")
                .param("neLatitude", "37.1").param("neLongitude", "127.1")
                .param("mode", "OTHER");
    }
}
