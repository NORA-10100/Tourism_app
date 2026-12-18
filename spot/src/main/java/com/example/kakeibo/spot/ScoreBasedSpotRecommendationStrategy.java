package com.example.kakeibo.spot;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

@Service
public class ScoreBasedSpotRecommendationStrategy implements SpotRecommendationStrategy {

    private static final int PREFERENCE_MAX = 67;
    private static final int WEATHER_MAX = 17;
    private static final int EVENT_MAX = 16;

    private final SpotService spotService;
    private final OpenMeteoWeatherService weatherService;
    private final MoodPreferenceMatcher preferenceMatcher;

    public ScoreBasedSpotRecommendationStrategy(SpotService spotService,
            OpenMeteoWeatherService weatherService, MoodPreferenceMatcher preferenceMatcher) {
        this.spotService = spotService;
        this.weatherService = weatherService;
        this.preferenceMatcher = preferenceMatcher;
    }

    @Override
    public List<SpotRecommendationView> rank(List<Spot> candidates, List<SpotEvent> events,
            LocalDate travelDate, String preference, String language) {
        List<SpotRecommendationView> scored = candidates.stream()
                .map(spot -> score(spot, events, travelDate, preference, language))
                .sorted(Comparator.comparing(SpotRecommendationView::eventMatch).reversed()
                        .thenComparing(SpotRecommendationView::score, Comparator.reverseOrder())
                        .thenComparing(view -> view.spot().name()))
                .toList();
        return scored;
    }

    private SpotRecommendationView score(Spot spot, List<SpotEvent> events,
            LocalDate travelDate, String preference, String language) {
        MoodPreferenceMatcher.Match preferenceMatch = preferenceMatcher.match(preference, spot);
        // 口コミ評価・混雑度は根拠のある外部データではないため採点に使いません。
        WeatherAssessment weather = weatherService.suitability(
                spot.getLatitude().doubleValue(), spot.getLongitude().doubleValue(),
                travelDate, spot.getEnvironmentType());
        SpotEvent matchingEvent = events.stream().filter(event -> matches(event, spot)).findFirst().orElse(null);
        int eventRaw = matchingEvent == null ? 0 : 10;

        int preferenceRaw = (int) clamp(preferenceMatch.score(), 0, 40);
        int weatherRaw = (int) clamp(weather.score(), 0, 10);
        // 残った3項目（元配点 40/10/10）を100点へ按分します。
        int totalRaw = preferenceRaw + weatherRaw + eventRaw;
        int total = (int) Math.round(totalRaw * 100.0 / 60.0);
        int[] points = allocate(total, new double[] {
                preferenceRaw * 100.0 / 60.0,
                weatherRaw * 100.0 / 60.0,
                eventRaw * 100.0 / 60.0
        }, new int[] { PREFERENCE_MAX, WEATHER_MAX, EVENT_MAX });

        List<String> reasons = new ArrayList<>();
        if (preference == null || preference.isBlank()) {
            reasons.add("希望・気分の指定がないため条件一致は基準点 (" + points[0] + "/" + PREFERENCE_MAX + ")");
        } else if (preferenceMatch.matchedTerms().isEmpty()) {
            reasons.add("登録説明に希望キーワードが見つかりませんでした ("
                    + points[0] + "/" + PREFERENCE_MAX + ")");
        } else {
            reasons.add("希望に合う登録情報: 「" + String.join("」「", preferenceMatch.matchedTerms())
                    + "」 (" + points[0] + "/" + PREFERENCE_MAX + ")");
        }
        if (!weather.forecastAvailable()) {
            reasons.add("旅行日の予報なし、天候適性は中立 (" + points[1] + "/" + WEATHER_MAX + ")");
        } else if (weather.rainy()) {
            reasons.add(("indoor".equals(spot.getEnvironmentType()) ? "雨予報のため屋内スポットを加点" : "雨予報のため屋外スポットを減点")
                    + " (" + points[1] + "/" + WEATHER_MAX + ")");
        } else {
            reasons.add(("indoor".equals(spot.getEnvironmentType()) ? "雨予報がなく屋内スポットは中立" : "雨予報がなく屋外向き")
                    + " (" + points[1] + "/" + WEATHER_MAX + ")");
        }
        reasons.add(matchingEvent == null ? "旅行日一致イベントなし (" + points[2] + "/" + EVENT_MAX + ")"
                : "イベント「" + matchingEvent.getEventName() + "」に一致 ("
                        + points[2] + "/" + EVENT_MAX + ")");
        return new SpotRecommendationView(spotService.viewOf(spot, language), total,
                List.copyOf(reasons), matchingEvent != null);
    }

    /**
     * 合計点を保ったまま、各項目の上限内で整数点を配分します。
     * 端数は小数部が大きい項目から配り、残りは上限に達していない項目へ順に配ります。
     */
    private static int[] allocate(int total, double[] exact, int[] maximums) {
        int[] points = new int[exact.length];
        int assigned = 0;
        for (int i = 0; i < exact.length; i++) {
            points[i] = Math.min(maximums[i], (int) Math.floor(exact[i]));
            assigned += points[i];
        }
        while (assigned < total) {
            int best = -1;
            double bestFraction = -1;
            for (int i = 0; i < exact.length; i++) {
                if (points[i] >= maximums[i]) {
                    continue;
                }
                double fraction = exact[i] - Math.floor(exact[i]);
                if (fraction > bestFraction) {
                    bestFraction = fraction;
                    best = i;
                }
            }
            if (best < 0) {
                break;
            }
            points[best]++;
            assigned++;
        }
        // 丸めで総合点を超えた場合だけ、端数の小さい項目から減らします。
        while (assigned > total) {
            int worst = -1;
            double worstFraction = Double.MAX_VALUE;
            for (int i = 0; i < exact.length; i++) {
                if (points[i] <= 0) {
                    continue;
                }
                double fraction = exact[i] - Math.floor(exact[i]);
                if (fraction < worstFraction) {
                    worstFraction = fraction;
                    worst = i;
                }
            }
            if (worst < 0) {
                break;
            }
            points[worst]--;
            assigned--;
        }
        return points;
    }

    private static boolean matches(SpotEvent event, Spot spot) {
        return event.getSpotId() != null && event.getSpotId().equals(spot.getId())
                || event.getArea() != null && event.getArea().equals(spot.getArea());
    }

    private static double clamp(double value, double min, double max) {
        return Math.min(max, Math.max(min, value));
    }
}
