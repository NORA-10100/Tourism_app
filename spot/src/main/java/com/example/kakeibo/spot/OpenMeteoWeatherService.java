package com.example.kakeibo.spot;

import java.time.LocalDate;
import java.time.Duration;
import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import tools.jackson.databind.JsonNode;

/** Retrieves a seven-day forecast without requiring an API key. */
@Service
public class OpenMeteoWeatherService {
    private static final Logger logger = LoggerFactory.getLogger(OpenMeteoWeatherService.class);
    private static final String FORECAST_URL = "https://api.open-meteo.com/v1/forecast";
    private final RestClient restClient = createRestClient();
    private final Map<ForecastKey, List<WeatherForecast>> forecastCache = new ConcurrentHashMap<>();

    public List<WeatherForecast> forecast(double latitude, double longitude) {
        return forecast(latitude, longitude, 7);
    }

    public WeatherAssessment suitability(double latitude, double longitude,
            LocalDate travelDate, String environmentType) {
        if (travelDate == null || travelDate.isBefore(LocalDate.now())
                || travelDate.isAfter(LocalDate.now().plusDays(15))) {
            return WeatherAssessment.neutral();
        }
        Optional<WeatherForecast> forecast = forecast(latitude, longitude, 16).stream()
                .filter(day -> day.date().equals(travelDate))
                .findFirst();
        if (forecast.isEmpty()) return WeatherAssessment.neutral();

        WeatherForecast day = forecast.get();
        boolean rainy = day.precipitationProbability() != null && day.precipitationProbability() >= 50
                || isRainCode(day.weatherCode());
        boolean indoor = "indoor".equals(environmentType);
        int score = rainy ? (indoor ? 10 : 0) : (indoor ? 5 : 10);
        return new WeatherAssessment(score, true, rainy);
    }

    private List<WeatherForecast> forecast(double latitude, double longitude, int forecastDays) {
        ForecastKey key = new ForecastKey(latitude, longitude, forecastDays);
        return forecastCache.computeIfAbsent(key, ignored -> loadForecast(latitude, longitude, forecastDays));
    }

    private List<WeatherForecast> loadForecast(double latitude, double longitude, int forecastDays) {
        try {
            String uri = UriComponentsBuilder.fromUriString(FORECAST_URL)
                    .queryParam("latitude", latitude)
                    .queryParam("longitude", longitude)
                    .queryParam("daily", "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max")
                    .queryParam("timezone", "Asia/Tokyo")
                    .queryParam("forecast_days", forecastDays)
                    .build().encode().toUriString();
            JsonNode response = restClient.get().uri(uri).accept(MediaType.APPLICATION_JSON)
                    .retrieve().body(JsonNode.class);
            JsonNode daily = response == null ? null : response.path("daily");
            if (daily == null) return List.of();

            JsonNode dates = daily.path("time");
            JsonNode codes = daily.path("weather_code");
            JsonNode maxima = daily.path("temperature_2m_max");
            JsonNode minima = daily.path("temperature_2m_min");
            JsonNode precipitation = daily.path("precipitation_probability_max");
            if (!dates.isArray() || dates.isEmpty() || !codes.isArray()
                    || !maxima.isArray() || !minima.isArray() || !precipitation.isArray()) {
                return List.of();
            }

            List<WeatherForecast> forecasts = new ArrayList<>();
            for (int i = 0; i < dates.size(); i++) {
                if (!dates.get(i).isTextual() || i >= codes.size() || i >= maxima.size()
                        || i >= minima.size() || i >= precipitation.size()
                        || !codes.get(i).canConvertToInt()) return List.of();
                WeatherCodeTable.Condition condition = WeatherCodeTable.japanese(codes.get(i).intValue());
                forecasts.add(new WeatherForecast(
                        LocalDate.parse(dates.get(i).asText()), condition.icon(), condition.name(),
                        numberOrNull(maxima.get(i)), numberOrNull(minima.get(i)),
                        precipitation.get(i).isNumber() ? precipitation.get(i).intValue() : null,
                        codes.get(i).intValue()));
            }
            return List.copyOf(forecasts);
        } catch (Exception e) {
            logger.warn("Open-Meteo forecast could not be retrieved", e);
            return List.of();
        }
    }

    private static RestClient createRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(requestFactory).build();
    }

    private static Double numberOrNull(JsonNode value) {
        return value.isNumber() ? value.doubleValue() : null;
    }

    private static boolean isRainCode(int code) {
        return (code >= 51 && code <= 67) || (code >= 80 && code <= 82)
                || (code >= 95 && code <= 99);
    }

    private record ForecastKey(double latitude, double longitude, int days) { }
}
