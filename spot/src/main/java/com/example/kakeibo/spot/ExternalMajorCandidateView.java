package com.example.kakeibo.spot;

public record ExternalMajorCandidateView(
        String source,
        String externalId,
        String name,
        String area,
        String category,
        Double latitude,
        Double longitude,
        Integer rate,
        String sourceUrl,
        double distanceKm,
        Integer score,
        java.util.List<String> reasons) {
}
