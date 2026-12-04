package com.example.kakeibo.spot;

import java.time.LocalDate;
import java.util.List;

/** Extension point for a future Gemini-backed spot suggestion implementation. */
public interface SpotRecommendationStrategy {
    List<SpotRecommendationView> rank(List<Spot> candidates, List<SpotEvent> events,
            LocalDate travelDate, String preference, String language);
}
