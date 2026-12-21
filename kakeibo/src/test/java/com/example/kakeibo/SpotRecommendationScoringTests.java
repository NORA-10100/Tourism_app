package com.example.kakeibo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyList;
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
    void travelDateAndPreferenceDoNotCollapseScoreToZero() {
        SpotService spotService = mock(SpotService.class);
        OpenMeteoWeatherService weatherService = mock(OpenMeteoWeatherService.class);
        when(spotService.viewOf(any(Spot.class), anyString())).thenReturn(mock(SpotView.class));
        when(weatherService.suitability(anyDouble(), anyDouble(), any(), anyString()))
                .thenReturn(WeatherAssessment.neutral());
        ScoreBasedSpotRecommendationStrategy strategy = new ScoreBasedSpotRecommendationStrategy(
                spotService, weatherService, new MoodPreferenceMatcher());
        Spot major = new Spot("美ら海水族館", "自然", "本部町", "major", "outdoor",
                new BigDecimal("26.6943"), new BigDecimal("127.8779"), null, null,
                "海と魚を見られる水族館", "", 20, new BigDecimal("4.5"));

        List<SpotRecommendationView> withConditions = strategy.rank(
                List.of(major), List.of(), LocalDate.now().plusDays(1), "海の景色を見たい", "ja");
        List<SpotRecommendationView> withoutDate = strategy.rank(
                List.of(major), List.of(), null, "海の景色を見たい", "ja");

        assertThat(withConditions.get(0).score()).isGreaterThan(0);
        assertThat(withoutDate.get(0).score()).isGreaterThan(0);
    }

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
        assertThat(recommendations.get(0).score()).isEqualTo(92);
        assertThat(recommendations.get(0).reasons())
                .containsExactly(
                        "希望に合う登録情報: 「綺麗」「景色」 (67/67)",
                        "旅行日の予報なし、天候適性は中立 (9/17)",
                        "イベント「地域イベント」に一致 (16/16)");
    }

    @Test
    void reviewAndCrowdValuesDoNotAffectScore() {
        SpotService spotService = mock(SpotService.class);
        OpenMeteoWeatherService weatherService = mock(OpenMeteoWeatherService.class);
        SpotView stubView = mock(SpotView.class);
        when(stubView.name()).thenReturn("静かな公園");
        when(spotService.viewOf(any(Spot.class), anyString())).thenReturn(stubView);
        when(weatherService.suitability(anyDouble(), anyDouble(), any(), anyString()))
                .thenReturn(WeatherAssessment.neutral());
        ScoreBasedSpotRecommendationStrategy strategy = new ScoreBasedSpotRecommendationStrategy(
                spotService, weatherService, new MoodPreferenceMatcher());

        Spot lowReviewQuiet = new Spot("静かな公園", "自然", "那覇市", "local", "outdoor",
                new BigDecimal("26.200000"), new BigDecimal("127.600000"), null, null,
                "景色を眺められる公園", "景色が素晴らしい", 0, new BigDecimal("1.0"));
        Spot highReviewCrowded = new Spot("静かな公園", "自然", "那覇市", "local", "outdoor",
                new BigDecimal("26.200000"), new BigDecimal("127.600000"), null, null,
                "景色を眺められる公園", "景色が素晴らしい", 100, new BigDecimal("5.0"));
        ReflectionTestUtils.setField(lowReviewQuiet, "id", 1);
        ReflectionTestUtils.setField(highReviewCrowded, "id", 2);

        List<SpotRecommendationView> recommendations = strategy.rank(
                List.of(lowReviewQuiet, highReviewCrowded), List.of(), LocalDate.now().plusDays(1),
                "景色を見たい", "ja");

        assertThat(recommendations).hasSize(2);
        assertThat(recommendations.get(0).score()).isEqualTo(recommendations.get(1).score());
        assertThat(recommendations).allSatisfy(view -> {
            assertThat(view.score()).isBetween(0, 100);
            assertThat(view.reasons()).noneMatch(reason -> reason.contains("口コミ") || reason.contains("混雑"));
            assertThat(reasonPoints(view.reasons())).isEqualTo(view.score());
        });
    }

    private static int reasonPoints(List<String> reasons) {
        int sum = 0;
        for (String reason : reasons) {
            java.util.regex.Matcher matcher = java.util.regex.Pattern
                    .compile("\\((\\d+)/\\d+\\)").matcher(reason);
            assertThat(matcher.find()).isTrue();
            sum += Integer.parseInt(matcher.group(1));
        }
        return sum;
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
        when(strategy.rank(any(SpotRecommendationRequest.class), anyList(), anyList()))
                .thenReturn(List.of());

        SpotRecommendationService service = new SpotRecommendationService(spots, events, history, strategy);
        service.recommend(new SpotRecommendationRequest(null, null, "local", null,
                null, "ja", 42));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Spot>> candidates = forClass(List.class);
        verify(strategy, times(1)).rank(any(SpotRecommendationRequest.class), candidates.capture(), anyList());
        assertThat(candidates.getValue()).extracting(Spot::getId).containsExactly(2);
    }

    @Test
    void restoresAllMatchingSpotsWhenEveryLocalSpotWasPreviouslySelected() {
        SpotRepository spots = mock(SpotRepository.class);
        SpotEventRepository events = mock(SpotEventRepository.class);
        SpotSelectionHistoryRepository history = mock(SpotSelectionHistoryRepository.class);
        SpotRecommendationStrategy strategy = mock(SpotRecommendationStrategy.class);
        List<Spot> locals = List.of(spot(2), spot(3), spot(4), spot(10));
        when(spots.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0)).thenReturn(locals);
        when(history.findAllByUserId(42)).thenReturn(locals.stream()
                .map(spot -> new SpotSelectionHistory(42, spot.getId())).toList());
        when(strategy.rank(any(SpotRecommendationRequest.class), anyList(), anyList()))
                .thenReturn(List.of());

        new SpotRecommendationService(spots, events, history, strategy).recommend(
                new SpotRecommendationRequest(null, null, "local", null, null, "ja", 42));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Spot>> candidates = forClass(List.class);
        verify(strategy).rank(any(SpotRecommendationRequest.class), candidates.capture(), anyList());
        assertThat(candidates.getValue()).extracting(Spot::getId).containsExactly(2, 3, 4, 10);
    }

    private static Spot spot(int id) {
        Spot spot = new Spot("Spot " + id, "自然", "那覇市", "local", "outdoor",
                new BigDecimal("26.200000"), new BigDecimal("127.600000"), null, null,
                "", "", 10, new BigDecimal("4.0"));
        ReflectionTestUtils.setField(spot, "id", id);
        return spot;
    }
}
