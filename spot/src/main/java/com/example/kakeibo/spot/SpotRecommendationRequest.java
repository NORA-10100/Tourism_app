package com.example.kakeibo.spot;

import java.time.LocalDate;

public record SpotRecommendationRequest(
        String area,
        String category,
        String spotType,
        LocalDate travelDate,
        String preference,
        String language,
        Integer userId) {
}
