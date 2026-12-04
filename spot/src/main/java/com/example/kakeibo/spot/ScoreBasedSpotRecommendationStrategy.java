package com.example.kakeibo.spot;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

@Service
public class ScoreBasedSpotRecommendationStrategy implements SpotRecommendationStrategy {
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
        int ratingScore = (int) Math.round(clamp(spot.getReviewScore() == null
                ? 0 : spot.getReviewScore().doubleValue(), 0, 5) * 4);
        int crowd = (int) clamp(spot.getCrowdScore() == null ? 50 : spot.getCrowdScore(), 0, 100);
        int crowdScore = (int) Math.round((100 - crowd) / 5.0);
        WeatherAssessment weather = weatherService.suitability(
                spot.getLatitude().doubleValue(), spot.getLongitude().doubleValue(),
                travelDate, spot.getEnvironmentType());
        SpotEvent matchingEvent = events.stream().filter(event -> matches(event, spot)).findFirst().orElse(null);
        int eventScore = matchingEvent == null ? 0 : 10;
        int score = preferenceMatch.score() + ratingScore + crowdScore + weather.score() + eventScore;

        List<String> reasons = new ArrayList<>();
        if (preference == null || preference.isBlank()) {
            reasons.add("希望・気分の指定がないため条件一致は基準点です (" + preferenceMatch.score() + "/40)");
        } else if (preferenceMatch.matchedTerms().isEmpty()) {
            reasons.add("登録説明・口コミ抜粋に希望キーワードが見つかりませんでした (" + preferenceMatch.score() + "/40)");
        } else {
            reasons.add("希望に合う登録情報: 「" + String.join("」「", preferenceMatch.matchedTerms())
                    + "」 (" + preferenceMatch.score() + "/40)");
        }
        reasons.add("口コミ評価 " + (spot.getReviewScore() == null ? "未登録" : "★" + spot.getReviewScore())
                + " (" + ratingScore + "/20)");
        reasons.add("混雑度 " + crowd + " (混雑の低さ " + crowdScore + "/20)");
        if (!weather.forecastAvailable()) {
            reasons.add("旅行日の予報なし、天候適性は中立 (5/10)");
        } else if (weather.rainy()) {
            reasons.add(("indoor".equals(spot.getEnvironmentType()) ? "雨予報のため屋内スポットを加点" : "雨予報のため屋外スポットを減点")
                    + " (" + weather.score() + "/10)");
        } else {
            reasons.add(("indoor".equals(spot.getEnvironmentType()) ? "雨予報がなく屋内スポットは中立" : "雨予報がなく屋外向き")
                    + " (" + weather.score() + "/10)");
        }
        reasons.add(matchingEvent == null ? "旅行日一致イベントなし (0/10)"
                : "イベント「" + matchingEvent.getEventName() + "」に一致 (10/10)");
        return new SpotRecommendationView(spotService.viewOf(spot, language), score,
                List.copyOf(reasons), matchingEvent != null);
    }

    private static boolean matches(SpotEvent event, Spot spot) {
        return event.getSpotId() != null && event.getSpotId().equals(spot.getId())
                || event.getArea() != null && event.getArea().equals(spot.getArea());
    }

    private static double clamp(double value, double min, double max) {
        return Math.min(max, Math.max(min, value));
    }
}
