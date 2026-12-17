package com.example.kakeibo.spot;

import java.time.LocalDate;

/** One daily Open-Meteo forecast for a spot. */
public record WeatherForecast(
        LocalDate date,
        String icon,
        String weatherName,
        Double maximumTemperature,
        Double minimumTemperature,
        Integer precipitationProbability,
        int weatherCode) {
}
