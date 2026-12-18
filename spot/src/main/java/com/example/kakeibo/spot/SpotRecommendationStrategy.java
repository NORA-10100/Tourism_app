package com.example.kakeibo.spot;

import java.time.LocalDate;
import java.util.List;

/** Extension point for spot suggestion strategies. */
public interface SpotRecommendationStrategy {
    List<SpotRecommendationView> rank(List<Spot> candidates, List<SpotEvent> events,
            LocalDate travelDate, String preference, String language);

    /**
     * 検索条件を含めてランキングします。既存の実装は条件のうち旅行日・希望・言語だけを使う
     * {@link #rank(List, List, LocalDate, String, String)} に委譲します。
     */
    default List<SpotRecommendationView> rank(SpotRecommendationRequest request,
            List<Spot> candidates, List<SpotEvent> events) {
        return rank(candidates, events, request.travelDate(), request.preference(), request.language());
    }
}
