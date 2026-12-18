package com.example.kakeibo.spot;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HttpClientUriTests {

    @Test
    void openTripMapRadiusUriContainsRequiredQueryParameters() {
        OpenTripMapProperties properties = new OpenTripMapProperties(
                "unit-test-key", "https://api.opentripmap.com/0.1/en", 500, 1000, 10, 60);
        HttpOpenTripMapClient client = new HttpOpenTripMapClient(properties);

        String uri = client.radiusUri(26.217, 127.7197, 500, 10);

        assertThat(uri).startsWith("https://api.opentripmap.com/0.1/en/places/radius?");
        assertThat(uri).contains("radius=500");
        assertThat(uri).contains("lon=127.7197");
        assertThat(uri).contains("lat=26.217");
        assertThat(uri).contains("limit=10");
        assertThat(uri).contains("apikey=unit-test-key");
    }

    @Test
    void openTripMapDetailsUriUsesXidPathAndApiKey() {
        OpenTripMapProperties properties = new OpenTripMapProperties(
                "unit-test-key", "https://api.opentripmap.com/0.1/en", 500, 1000, 10, 60);
        HttpOpenTripMapClient client = new HttpOpenTripMapClient(properties);

        String uri = client.detailsUri("W123");

        assertThat(uri).startsWith("https://api.opentripmap.com/0.1/en/places/xid/W123?");
        assertThat(uri).contains("apikey=unit-test-key");
    }

    @Test
    void geminiUriUsesConfiguredModel() {
        GeminiProperties properties = new GeminiProperties(
                "unit-test-key", "gemini-2.5-flash-lite",
                "https://generativelanguage.googleapis.com/v1beta/", 5, 60);
        HttpGeminiClient client = new HttpGeminiClient(properties);

        assertThat(client.generateUri()).isEqualTo(
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-lite:generateContent");
    }
}
