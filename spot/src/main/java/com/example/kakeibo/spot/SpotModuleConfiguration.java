package com.example.kakeibo.spot;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Explicitly registers the spot module when embedded in the kakeibo application. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({OpenTripMapProperties.class, GeminiProperties.class})
@Import({SpotController.class, SpotService.class, SpotRecommendationService.class,
        ScoreBasedSpotRecommendationStrategy.class, EvidenceBasedSpotRecommendationStrategy.class,
        SpotEvidenceService.class, SpotReasonPromptBuilder.class, OpenTripMapSpotMatcher.class,
        HttpOpenTripMapClient.class, HttpGeminiClient.class,
        MoodPreferenceMatcher.class, SpotSelectionHistoryService.class, TravelPlanService.class,
        OpenMeteoWeatherService.class, SpotDemoDataInitializer.class})
public class SpotModuleConfiguration {
}
