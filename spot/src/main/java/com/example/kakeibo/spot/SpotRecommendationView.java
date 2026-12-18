package com.example.kakeibo.spot;

import java.util.List;

public record SpotRecommendationView(
        SpotView spot,
        int score,
        List<String> reasons,
        boolean eventMatch,
        SpotEvidence evidence) {

    public SpotRecommendationView(SpotView spot, int score, List<String> reasons, boolean eventMatch) {
        this(spot, score, reasons, eventMatch, SpotEvidence.none());
    }
}
