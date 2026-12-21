package com.example.kakeibo.spot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;


class SpotEvidenceRecommendationTests {

    private static final String OTM_TEST_KEY = "unit-test-opentripmap";
    private static final String GEMINI_TEST_KEY = "unit-test-gemini";
    private static final String WIKIPEDIA_URL = "https://en.wikipedia.org/wiki/Shuri_Castle";
    private static final String ENGLISH_EXTRACT =
            "Shuri Castle is a Ryukyuan gusuku castle in Shuri, Okinawa, Japan.";

    @Test
    void generatesSourceAttachedReasonInOneBatchForTopSpots() {
        Fixture fixture = new Fixture(OTM_TEST_KEY, GEMINI_TEST_KEY);
        Spot shuri = spot(1, "{\"ja\":\"首里城公園\",\"en\":\"Shuri Castle Park\"}",
                "文化", "那覇市", "major", "outdoor", "26.217000", "127.719700", 70, "4.3");
        Spot kokusai = spot(2, "{\"ja\":\"国際通り\",\"en\":\"Kokusai Street\"}",
                "グルメ", "那覇市", "major", "outdoor", "26.216000", "127.689000", 80, "4.0");
        OpenTripMapCandidate castle = new OpenTripMapCandidate(
                "W123", "Shuri Castle", 6, "historic", 26.2172, 127.7198);

        when(fixture.otm.searchRadius(anyDouble(), anyDouble(), anyInt(), anyInt()))
                .thenReturn(List.of(castle));
        when(fixture.otm.details("W123")).thenReturn(Optional.of(details()));
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        when(fixture.gemini.generateJson(prompt.capture()))
                .thenReturn(Optional.of("[{\"spotId\":1,\"reason\":\"首里城公園は沖縄の歴史と文化を感じられる文化施設で、希望の「歴史」に合います。\"}]"));

        LocalDate travelDate = LocalDate.now().plusDays(1);
        SpotRecommendationRequest request = new SpotRecommendationRequest(
                "那覇市", "文化", "major", travelDate, "歴史を感じたい", "ja", 987654);

        List<SpotRecommendationView> result = fixture.strategy.rank(
                request, List.of(shuri, kokusai), List.of());

        // スコア計算は既存方式のまま。
        List<SpotRecommendationView> baseline = fixture.scoreBased.rank(
                List.of(shuri, kokusai), List.of(), travelDate, "歴史を感じたい", "ja");
        assertThat(result).extracting(SpotRecommendationView::score)
                .containsExactlyElementsOf(baseline.stream().map(SpotRecommendationView::score).toList());

        SpotRecommendationView shuriView = result.stream()
                .filter(view -> view.spot().id() == 1).findFirst().orElseThrow();
        assertThat(shuriView.evidence().hasProposal()).isTrue();
        assertThat(shuriView.evidence().proposalReason()).contains("首里城公園");
        assertThat(shuriView.evidence().sourceUrl()).isEqualTo(WIKIPEDIA_URL);
        assertThat(shuriView.evidence().sourceLabel()).isEqualTo("OpenTripMap");
        assertThat(shuriView.evidence().rate()).isEqualTo(6);
        assertThat(shuriView.reasons()).noneMatch(reason -> reason.contains("OpenTripMap人気度"));
        assertThat(shuriView.reasons()).noneMatch(reason -> reason.contains("Ryukyuan"));
        assertThat(shuriView.reasons()).noneMatch(reason -> reason.contains("http"));

        // 名前が一致しないスポットは、別スポットの説明を根拠にせず DB 理由のまま。
        SpotRecommendationView kokusaiView = result.stream()
                .filter(view -> view.spot().id() == 2).findFirst().orElseThrow();
        assertThat(kokusaiView.evidence().hasAny()).isFalse();
        assertThat(kokusaiView.reasons()).noneMatch(reason -> reason.contains("口コミ") || reason.contains("混雑"));

        // 上位スポット全件を1回の Gemini リクエストにまとめ、個人情報は送らない。
        verify(fixture.gemini, times(1)).generateJson(prompt.capture());
        String sentPrompt = prompt.getValue();
        assertThat(sentPrompt).contains("Shuri Castle Park");
        assertThat(sentPrompt).contains("Kokusai Street");
        assertThat(sentPrompt).contains(ENGLISH_EXTRACT);
        assertThat(sentPrompt).doesNotContain("987654");
    }

    @Test
    void returnsScoreBasedReasonsWithoutCallingApisWhenKeysAreUnset() {
        Fixture fixture = new Fixture("", "");
        Spot shuri = shuri();

        SpotRecommendationRequest request = new SpotRecommendationRequest(
                "那覇市", "文化", "major", LocalDate.now().plusDays(1), "歴史", "ja", 1);
        List<SpotRecommendationView> result = fixture.strategy.rank(request, List.of(shuri), List.of());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).evidence().hasAny()).isFalse();
        assertThat(result.get(0).reasons())
                .noneMatch(reason -> reason.contains("口コミ") || reason.contains("混雑"));
        verifyNoInteractions(fixture.otm, fixture.gemini);
    }

    @Test
    void fallsBackToScoreReasonsWhenGeminiReturnsQuotaError() {
        Fixture fixture = new Fixture(OTM_TEST_KEY, GEMINI_TEST_KEY);
        Spot shuri = shuri();
        OpenTripMapCandidate castle = new OpenTripMapCandidate(
                "W123", "Shuri Castle", 6, "historic", 26.2172, 127.7198);
        when(fixture.otm.searchRadius(anyDouble(), anyDouble(), anyInt(), anyInt()))
                .thenReturn(List.of(castle));
        when(fixture.otm.details("W123")).thenReturn(Optional.of(details()));
        // HttpGeminiClient は 429 で empty を返す。
        when(fixture.gemini.generateJson(anyString())).thenReturn(Optional.empty());

        SpotRecommendationRequest request = new SpotRecommendationRequest(
                "那覇市", "文化", "major", LocalDate.now().plusDays(1), "歴史", "ja", 1);
        List<SpotRecommendationView> result = fixture.strategy.rank(request, List.of(shuri), List.of());

        assertThat(result).hasSize(1);
        SpotRecommendationView view = result.get(0);
        assertThat(view.evidence().hasProposal()).isFalse();
        assertThat(view.evidence().sourceUrl()).isEqualTo(WIKIPEDIA_URL);
        assertThat(view.reasons()).noneMatch(reason -> reason.contains("口コミ") || reason.contains("混雑"));
        assertThat(view.evidence().rate()).isEqualTo(6);
    }

    @Test
    void doesNotCallGeminiWhenOnlyUnrelatedNamesExist() {
        Fixture fixture = new Fixture(OTM_TEST_KEY, GEMINI_TEST_KEY);
        Spot shuri = shuri();
        OpenTripMapCandidate museum = new OpenTripMapCandidate(
                "N456", "Okinawa Prefectural Museum", 4, "museum", 26.2168, 127.7198);
        when(fixture.otm.searchRadius(anyDouble(), anyDouble(), anyInt(), anyInt()))
                .thenReturn(List.of(museum));

        SpotRecommendationRequest request = new SpotRecommendationRequest(
                "那覇市", "文化", "major", LocalDate.now().plusDays(1), "歴史", "ja", 1);
        List<SpotRecommendationView> result = fixture.strategy.rank(request, List.of(shuri), List.of());

        assertThat(result.get(0).evidence().hasAny()).isFalse();
        verify(fixture.otm, never()).details(anyString());
        verify(fixture.gemini, never()).generateJson(anyString());
    }

    @Test
    void rejectsMismatchedDetailName() {
        Fixture fixture = new Fixture(OTM_TEST_KEY, GEMINI_TEST_KEY);
        Spot shuri = shuri();
        OpenTripMapCandidate castle = new OpenTripMapCandidate(
                "W123", "Shuri Castle", 6, "historic", 26.2172, 127.7198);
        when(fixture.otm.searchRadius(anyDouble(), anyDouble(), anyInt(), anyInt()))
                .thenReturn(List.of(castle));
        when(fixture.otm.details("W123")).thenReturn(Optional.of(new OpenTripMapDetails(
                "W123", "Okinawa Prefectural Museum", 4, ENGLISH_EXTRACT, WIKIPEDIA_URL)));

        SpotRecommendationRequest request = new SpotRecommendationRequest(
                "那覇市", "文化", "major", LocalDate.now().plusDays(1), "歴史", "ja", 1);
        List<SpotRecommendationView> result = fixture.strategy.rank(request, List.of(shuri), List.of());

        assertThat(result.get(0).evidence().hasAny()).isFalse();
        verify(fixture.gemini, never()).generateJson(anyString());
    }

    @Test
    void usesNextMatchingCandidateWhenNearestHasNoExtract() {
        Fixture fixture = new Fixture(OTM_TEST_KEY, GEMINI_TEST_KEY);
        Spot shuri = shuri();
        OpenTripMapCandidate nearest = new OpenTripMapCandidate(
                "W124", "Shuri Castle", 1, "historic", 26.2171, 127.7198);
        OpenTripMapCandidate withExtract = new OpenTripMapCandidate(
                "W123", "Shuri Castle", 7, "historic", 26.2172, 127.7198);
        when(fixture.otm.searchRadius(anyDouble(), anyDouble(), anyInt(), anyInt()))
                .thenReturn(List.of(nearest, withExtract));
        when(fixture.otm.details("W124")).thenReturn(Optional.of(new OpenTripMapDetails(
                "W124", "Shuri Castle", 1, " ", "https://opentripmap.com/en/card/W124")));
        when(fixture.otm.details("W123")).thenReturn(Optional.of(details()));
        when(fixture.gemini.generateJson(anyString()))
                .thenReturn(Optional.of("[{\"spotId\":1,\"reason\":\"首里城公園は歴史を感じられる場所です。\"}]"));

        SpotRecommendationRequest request = new SpotRecommendationRequest(
                "那覇市", "文化", "major", LocalDate.now().plusDays(1), "歴史", "ja", 1);
        List<SpotRecommendationView> result = fixture.strategy.rank(request, List.of(shuri), List.of());

        SpotRecommendationView view = result.get(0);
        assertThat(view.evidence().hasProposal()).isTrue();
        assertThat(view.evidence().sourceUrl()).isEqualTo(WIKIPEDIA_URL);
        assertThat(view.evidence().proposalReason()).contains("歴史");
        verify(fixture.otm).details("W124");
        verify(fixture.otm).details("W123");
    }

    @Test
    void cachesResultsForTheSameConditionsAndSpotSet() {
        Fixture fixture = new Fixture(OTM_TEST_KEY, GEMINI_TEST_KEY);
        Spot shuri = shuri();
        OpenTripMapCandidate castle = new OpenTripMapCandidate(
                "W123", "Shuri Castle", 6, "historic", 26.2172, 127.7198);
        when(fixture.otm.searchRadius(anyDouble(), anyDouble(), anyInt(), anyInt()))
                .thenReturn(List.of(castle));
        when(fixture.otm.details("W123")).thenReturn(Optional.of(details()));
        when(fixture.gemini.generateJson(anyString()))
                .thenReturn(Optional.of("[{\"spotId\":1,\"reason\":\"歴史を感じられる場所です。\"}]"));

        SpotRecommendationRequest request = new SpotRecommendationRequest(
                "那覇市", "文化", "major", LocalDate.now().plusDays(1), "歴史", "ja", 1);
        fixture.strategy.rank(request, List.of(shuri), List.of());
        fixture.strategy.rank(request, List.of(shuri), List.of());

        verify(fixture.otm, times(1)).details("W123");
        verify(fixture.gemini, times(1)).generateJson(anyString());
    }

    @Test
    void localSpotUsesDatabaseReasonsWithoutExternalEvidence() {
        Fixture fixture = new Fixture(OTM_TEST_KEY, GEMINI_TEST_KEY);
        Spot local = new Spot("{\"ja\":\"海辺の散歩道\",\"en\":\"Seaside Walk\"}",
                "自然", "読谷村", "local", "outdoor",
                new BigDecimal("26.400000"), new BigDecimal("127.700000"), null, null,
                "綺麗な景色を眺められる静かな散歩道", "景色が素晴らしい",
                20, new BigDecimal("4.5"));
        ReflectionTestUtils.setField(local, "id", 11);
        OpenTripMapCandidate unrelated = new OpenTripMapCandidate(
                "N999", "Village Office", 2, "town", 26.4001, 127.7001);
        when(fixture.otm.searchRadius(anyDouble(), anyDouble(), anyInt(), anyInt()))
                .thenReturn(List.of(unrelated));

        SpotRecommendationRequest request = new SpotRecommendationRequest(
                "読谷村", "自然", "local", null, "景色", "ja", 1);
        List<SpotRecommendationView> result = fixture.strategy.rank(request, List.of(local), List.of());

        assertThat(result).hasSize(1);
        SpotRecommendationView view = result.get(0);
        assertThat(view.evidence().hasAny()).isFalse();
        assertThat(view.reasons()).anyMatch(reason -> reason.contains("希望に合う登録情報"));
        assertThat(view.reasons()).anyMatch(reason -> reason.contains("景色"));
        verify(fixture.gemini, never()).generateJson(anyString());
    }

    private static Spot shuri() {
        return spot(1, "{\"ja\":\"首里城公園\",\"en\":\"Shuri Castle Park\"}",
                "文化", "那覇市", "major", "outdoor", "26.217000", "127.719700", 70, "4.3");
    }

    private static Spot spot(int id, String names, String category, String area, String spotType,
            String environmentType, String latitude, String longitude, int crowd, String review) {
        Spot spot = new Spot(names, category, area, spotType, environmentType,
                new BigDecimal(latitude), new BigDecimal(longitude), null, null,
                "説明", "口コミ抜粋", crowd, new BigDecimal(review));
        ReflectionTestUtils.setField(spot, "id", id);
        return spot;
    }

    private static OpenTripMapDetails details() {
        return new OpenTripMapDetails("W123", "Shuri Castle", 6, ENGLISH_EXTRACT, WIKIPEDIA_URL);
    }

    private static SpotView view(Spot spot, String language) {
        return new SpotView(
                spot.getId(),
                LocalizedText.resolve(spot.getName(), language),
                SpotView.categoryCode(spot.getCategory()),
                spot.getCategory(),
                spot.getArea(),
                spot.getBusinessHours(),
                spot.getAccessInfo(),
                spot.getLatitude().doubleValue(),
                spot.getLongitude().doubleValue(),
                spot.getEnvironmentType(),
                spot.getDescription(),
                spot.getOfficialSiteUrl(),
                spot.getSource(),
                spot.getExternalId(),
                spot.getSourceUrl(),
                spot.getPopularityRate(),
                spot.getOfficialInfoSourceUrl(),
                spot.getOfficialInfoQuote(),
                spot.getOfficialInfoFetchedAt(),
                spot.getImageUrl(),
                spot.getImageSourceUrl(),
                spot.getImageLicense());
    }

    private static final class Fixture {
        final SpotService spotService = mock(SpotService.class);
        final OpenMeteoWeatherService weather = mock(OpenMeteoWeatherService.class);
        final OpenTripMapClient otm = mock(OpenTripMapClient.class);
        final GeminiClient gemini = mock(GeminiClient.class);
        final ScoreBasedSpotRecommendationStrategy scoreBased;
        final EvidenceBasedSpotRecommendationStrategy strategy;

        Fixture(String otmKey, String geminiKey) {
            when(spotService.viewOf(any(Spot.class), anyString()))
                    .thenAnswer(invocation -> view(invocation.getArgument(0), invocation.getArgument(1)));
            when(weather.suitability(anyDouble(), anyDouble(), nullable(LocalDate.class), anyString()))
                    .thenReturn(WeatherAssessment.neutral());
            this.scoreBased = new ScoreBasedSpotRecommendationStrategy(
                    spotService, weather, new MoodPreferenceMatcher());
            OpenTripMapProperties otmProperties = new OpenTripMapProperties(
                    otmKey, "https://api.opentripmap.com/0.1/en", 500, 1000, 10, 60);
            GeminiProperties geminiProperties = new GeminiProperties(
                    geminiKey, "gemini-2.5-flash-lite",
                    "https://generativelanguage.googleapis.com/v1beta", 5, 60);
            SpotEvidenceService evidenceService = new SpotEvidenceService(
                    otm, new OpenTripMapSpotMatcher(), gemini,
                    otmProperties, geminiProperties, new SpotReasonPromptBuilder());
            this.strategy = new EvidenceBasedSpotRecommendationStrategy(
                    scoreBased, evidenceService, geminiProperties);
        }
    }
}
