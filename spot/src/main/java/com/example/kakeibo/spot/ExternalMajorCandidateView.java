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
        java.util.List<String> reasons,
        String imageUrl,
        String imageSourceUrl,
        String imageLicense) {

    public ExternalMajorCandidateView(String source, String externalId, String name, String area,
            String category, Double latitude, Double longitude, Integer rate, String sourceUrl,
            double distanceKm, Integer score, java.util.List<String> reasons) {
        this(source, externalId, name, area, category, latitude, longitude, rate, sourceUrl,
                distanceKm, score, reasons, null, null, null);
    }
}
