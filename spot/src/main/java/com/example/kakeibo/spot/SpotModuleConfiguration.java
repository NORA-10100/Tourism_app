package com.example.kakeibo.spot;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Explicitly registers the spot module when embedded in the kakeibo application. */
@Configuration(proxyBeanMethods = false)
@Import({SpotController.class, SpotService.class, SpotRecommendationService.class,
        ScoreBasedSpotRecommendationStrategy.class, MoodPreferenceMatcher.class,
        SpotSelectionHistoryService.class, TravelPlanService.class,
        OpenMeteoWeatherService.class, SpotDemoDataInitializer.class})
public class SpotModuleConfiguration {
}
