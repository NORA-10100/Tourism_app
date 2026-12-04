package com.example.kakeibo.spot;

import java.util.List;

public record SpotRecommendationView(
        SpotView spot,
        int score,
        List<String> reasons,
        boolean eventMatch) {
}
