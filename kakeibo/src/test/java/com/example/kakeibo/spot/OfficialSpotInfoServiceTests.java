package com.example.kakeibo.spot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

class OfficialSpotInfoServiceTests {

    @Test
    void rejectsLocalhostAndPrivateUrls() {
        assertThat(OfficialSpotInfoService.safeHttpUrl("http://localhost/page")).isFalse();
        assertThat(OfficialSpotInfoService.safeHttpUrl("http://127.0.0.1/page")).isFalse();
        assertThat(OfficialSpotInfoService.safeHttpUrl("http://10.0.0.1/page")).isFalse();
        assertThat(OfficialSpotInfoService.safeHttpUrl("javascript:alert(1)")).isFalse();
    }

    @Test
    void robotsDisallowBlocksMatchingPath() {
        assertThat(OfficialSpotInfoService.robotsDisallow("User-agent: *\nDisallow: /private", "/private/page")).isTrue();
        assertThat(OfficialSpotInfoService.robotsDisallow("User-agent: *\nDisallow: /private", "/public")).isFalse();
    }

    @Test
    void extractedResultRequiresQuotedTextFromPage() {
        OfficialSiteHttpClient http = mock(OfficialSiteHttpClient.class);
        GeminiClient gemini = mock(GeminiClient.class);
        PublicSpotInfoClient publicClient = mock(PublicSpotInfoClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        Spot spot = spotWithUrl("https://example.com/");
        when(http.robotsTxt("https://example.com")).thenReturn(Optional.of(""));
        when(http.fetch("https://example.com/")).thenReturn(Optional.of(
                new FetchedSitePage("https://example.com/", "text/html",
                        "<html><body><p>営業時間 9:00-17:00</p></body></html>")));
        when(gemini.generateJson(any())).thenReturn(Optional.of(
                "{\"opening_hours\":\"9:00-17:00\",\"access\":\"\",\"quote\":\"営業時間 9:00-17:00\"}"));

        OfficialSpotInfoService service = new OfficialSpotInfoService(
                http, gemini, publicClient, repository, new ObjectMapper());
        service.refresh(spot);

        assertThat(spot.getBusinessHours()).isEqualTo("9:00-17:00");
        assertThat(spot.getOfficialInfoQuote()).isEqualTo("営業時間 9:00-17:00");
        verify(repository).saveAndFlush(spot);
    }

    @Test
    void missingQuoteDoesNotStoreExtractedResult() {
        OfficialSiteHttpClient http = mock(OfficialSiteHttpClient.class);
        GeminiClient gemini = mock(GeminiClient.class);
        PublicSpotInfoClient publicClient = mock(PublicSpotInfoClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        Spot spot = spotWithUrl("https://example.com/");
        when(http.robotsTxt("https://example.com")).thenReturn(Optional.of(""));
        when(http.fetch("https://example.com/")).thenReturn(Optional.of(
                new FetchedSitePage("https://example.com/", "text/html",
                        "<html><body><p>営業時間 9:00-17:00</p></body></html>")));
        when(gemini.generateJson(any())).thenReturn(Optional.of(
                "{\"opening_hours\":\"10:00-18:00\",\"access\":\"\",\"quote\":\"架空の営業時間\"}"));

        OfficialSpotInfoService service = new OfficialSpotInfoService(
                http, gemini, publicClient, repository, new ObjectMapper());
        service.refresh(spot);

        assertThat(spot.getOfficialInfoQuote()).isNull();
        verify(repository, never()).saveAndFlush(spot);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"Wikidata P856", "OpenStreetMap", "Wikivoyage"})
    void publicFallbackStoresAvailableSource(String sourceName) {
        OfficialSiteHttpClient http = mock(OfficialSiteHttpClient.class);
        GeminiClient gemini = mock(GeminiClient.class);
        PublicSpotInfoClient publicClient = mock(PublicSpotInfoClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        Spot spot = spotWithUrl(null);
        when(publicClient.lookup("テストスポット", "那覇市")).thenReturn(Optional.of(
                new PublicSpotInfo("https://example.com/source", sourceName,
                        "公開情報の本文", "公開情報の本文")));

        OfficialSpotInfoService service = new OfficialSpotInfoService(
                http, gemini, publicClient, repository, new ObjectMapper());
        service.refresh(spot);

        assertThat(spot.getOfficialInfoSourceUrl()).isEqualTo("https://example.com/source");
        assertThat(spot.getOfficialInfoQuote()).isEqualTo("公開情報の本文");
        verify(repository).saveAndFlush(spot);
    }

    private static Spot spotWithUrl(String url) {
        Spot spot = new Spot("テストスポット", "文化", "那覇市",
                BigDecimal.valueOf(26.2), BigDecimal.valueOf(127.7),
                null, null, null, null);
        spot.setOfficialSiteUrl(url);
        return spot;
    }
}
