package com.example.kakeibo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import static org.mockito.ArgumentCaptor.forClass;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.example.kakeibo.spot.MoodPreferenceMatcher;
import com.example.kakeibo.spot.OpenMeteoWeatherService;
import com.example.kakeibo.spot.ScoreBasedSpotRecommendationStrategy;
import com.example.kakeibo.spot.Spot;
import com.example.kakeibo.spot.SpotEvent;
import com.example.kakeibo.spot.SpotEventRepository;
import com.example.kakeibo.spot.SpotRecommendationRequest;
import com.example.kakeibo.spot.SpotRecommendationService;
import com.example.kakeibo.spot.SpotRecommendationStrategy;
import com.example.kakeibo.spot.SpotSelectionHistory;
import com.example.kakeibo.spot.SpotSelectionHistoryRepository;
import com.example.kakeibo.spot.SpotRepository;
import com.example.kakeibo.spot.SpotRecommendationView;
import com.example.kakeibo.spot.SpotService;
import com.example.kakeibo.spot.SpotView;
import com.example.kakeibo.spot.WeatherAssessment;

class SpotRecommendationScoringTests {

    @Test
    void scoresMoodAndPrioritizesAnEventOnTheTravelDate() {
        SpotService spotService = mock(SpotService.class);
        OpenMeteoWeatherService weatherService = mock(OpenMeteoWeatherService.class);
        when(spotService.viewOf(any(Spot.class), anyString())).thenReturn(mock(SpotView.class));
        when(weatherService.suitability(anyDouble(), anyDouble(), any(), anyString()))
                .thenReturn(WeatherAssessment.neutral());
        ScoreBasedSpotRecommendationStrategy strategy = new ScoreBasedSpotRecommendationStrategy(
                spotService, weatherService, new MoodPreferenceMatcher());

        Spot eventSpot = new Spot("海辺の展望台", "自然", "那覇市", "local", "outdoor",
                new BigDecimal("26.200000"), new BigDecimal("127.600000"), null, null,
                "綺麗な景色を眺められる", "景色が素晴らしい", 40, new BigDecimal("4.0"));
        Spot otherSpot = new Spot("市内施設", "文化", "浦添市", "local", "indoor",
                new BigDecimal("26.200000"), new BigDecimal("127.600000"), null, null,
                "展示施設", "", 40, new BigDecimal("4.0"));
        LocalDate travelDate = LocalDate.now().plusDays(1);
        SpotEvent event = new SpotEvent(travelDate, "地域イベント", null, "那覇市");

        List<SpotRecommendationView> recommendations = strategy.rank(
                List.of(otherSpot, eventSpot), List.of(event), travelDate,
                "今日は綺麗な景色を見たい", "ja");

        assertThat(recommendations).hasSize(2);
        assertThat(recommendations.get(0).eventMatch()).isTrue();
        assertThat(recommendations.get(0).score()).isEqualTo(83);
        assertThat(recommendations.get(0).reasons()).anyMatch(reason -> reason.contains("40/40"));
        assertThat(recommendations.get(0).reasons()).anyMatch(reason -> reason.contains("イベント"));
    }

    @Test
    void excludesSpotsPreviouslySelectedByTheSignedInUser() {
        SpotRepository spots = mock(SpotRepository.class);
        SpotEventRepository events = mock(SpotEventRepository.class);
        SpotSelectionHistoryRepository history = mock(SpotSelectionHistoryRepository.class);
        SpotRecommendationStrategy strategy = mock(SpotRecommendationStrategy.class);
        Spot selected = spot(1);
        Spot alternative = spot(2);
        when(spots.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0))
                .thenReturn(List.of(selected, alternative));
        when(history.findAllByUserId(42)).thenReturn(List.of(new SpotSelectionHistory(42, 1)));
        when(strategy.rank(anyList(), anyList(), nullable(LocalDate.class), any(), any()))
                .thenReturn(List.of());

        SpotRecommendationService service = new SpotRecommendationService(spots, events, history, strategy);
        service.recommend(new SpotRecommendationRequest(null, null, "local", null,
                null, "ja", 42));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Spot>> candidates = forClass(List.class);
        verify(strategy, times(1)).rank(candidates.capture(), anyList(), nullable(LocalDate.class), any(), any());
        assertThat(candidates.getValue()).extracting(Spot::getId).containsExactly(2);
    }

    private static Spot spot(int id) {
        Spot spot = new Spot("Spot " + id, "自然", "那覇市", "local", "outdoor",
                new BigDecimal("26.200000"), new BigDecimal("127.600000"), null, null,
                "", "", 10, new BigDecimal("4.0"));
        ReflectionTestUtils.setField(spot, "id", id);
        return spot;
    }
}
