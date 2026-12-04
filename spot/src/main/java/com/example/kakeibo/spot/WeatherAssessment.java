package com.example.kakeibo.spot;

public record WeatherAssessment(int score, boolean forecastAvailable, boolean rainy) {
    public static WeatherAssessment neutral() {
        return new WeatherAssessment(5, false, false);
    }
}
