package com.example.kakeibo.spot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class ExternalMajorSpotServiceTests {

    @Test
    void injectedPublicInfoAddsPhotoAndPreservesItWhenNameIsTranslated() {
        OpenTripMapClient client = mock(OpenTripMapClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        GeminiClient gemini = mock(GeminiClient.class);
        PublicSpotInfoClient publicInfo = mock(PublicSpotInfoClient.class);
        when(repository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0)).thenReturn(List.of());
        when(client.searchRadius(any(Double.class), any(Double.class), any(Integer.class), any(Integer.class)))
                .thenReturn(List.of(new OpenTripMapCandidate(
                        "W1", "Okinawa Churaumi Aquarium", 5, "museum", 26.6943, 127.8779)));
        when(publicInfo.lookup(any(), any())).thenReturn(Optional.of(
                new PublicSpotInfo("https://ja.wikipedia.org/wiki/沖縄美ら海水族館", "Wikipedia",
                        "text", "text", "https://upload.wikimedia.org/photo.jpg",
                        "https://commons.wikimedia.org/", "CC BY-SA")));
        when(gemini.generateJson(any())).thenReturn(Optional.of("{\"W1\":\"沖縄美ら海水族館\"}"));

        ExternalMajorSpotService service = new ExternalMajorSpotService(client, repository, gemini, publicInfo);
        List<ExternalMajorCandidateView> found = service.search(List.of("名護市"), "ja");

        assertThat(found).hasSize(1);
        assertThat(found.get(0).name()).isEqualTo("沖縄美ら海水族館");
        assertThat(found.get(0).imageUrl()).isEqualTo("https://upload.wikimedia.org/photo.jpg");
        assertThat(found.get(0).imageSourceUrl()).isEqualTo("https://commons.wikimedia.org/");
    }

    @Test
    void photoLookupRetriesEnglishNameAndDoesNotCacheMissingPhoto() {
        OpenTripMapClient client = mock(OpenTripMapClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        GeminiClient gemini = mock(GeminiClient.class);
        PublicSpotInfoClient publicInfo = mock(PublicSpotInfoClient.class);
        when(repository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0)).thenReturn(List.of());
        when(client.searchRadius(any(Double.class), any(Double.class), any(Integer.class), any(Integer.class)))
                .thenReturn(List.of(new OpenTripMapCandidate("W1", "Shuri Castle", 5,
                        "historic", 26.2170, 127.7195)));
        when(gemini.generateJson(any())).thenReturn(Optional.of("{\"W1\":\"首里城\"}"));
        when(publicInfo.lookup(any(), any())).thenReturn(Optional.empty())
                .thenReturn(Optional.of(new PublicSpotInfo("https://example.org/page", "Wikipedia", "text", "text",
                        "https://upload.wikimedia.org/shuri.jpg", "https://example.org/page", "CC BY-SA")));

        ExternalMajorSpotService service = new ExternalMajorSpotService(client, repository, gemini, publicInfo);
        List<ExternalMajorCandidateView> first = service.search(List.of("那覇市"), "ja");

        assertThat(first.get(0).imageUrl()).isEqualTo("https://upload.wikimedia.org/shuri.jpg");
        assertThat(first.get(0).imageSourceUrl()).isEqualTo("https://example.org/page");
        verify(publicInfo, org.mockito.Mockito.times(2)).lookup(any(), any());
    }

    @Test
    void detailsFailureUsesCachedSearchCandidateForUpsert() {
        OpenTripMapClient client = mock(OpenTripMapClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        PublicSpotInfoClient publicInfo = mock(PublicSpotInfoClient.class);
        when(repository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0)).thenReturn(List.of());
        when(repository.findBySourceAndExternalId("opentripmap", "W233973634"))
                .thenReturn(Optional.empty());
        when(client.searchRadius(any(Double.class), any(Double.class), any(Integer.class), any(Integer.class)))
                .thenReturn(List.of(new OpenTripMapCandidate(
                        "W233973634", "ANA SPORTS PARK 浦添", 5, "sport", 26.2510, 127.7190)));
        when(client.details("W233973634")).thenReturn(Optional.empty());
        when(publicInfo.lookup(any(), any())).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any(Spot.class))).thenAnswer(invocation -> {
            Spot spot = invocation.getArgument(0);
            ReflectionTestUtils.setField(spot, "id", 301);
            return spot;
        });

        ExternalMajorSpotService service = new ExternalMajorSpotService(client, repository, null, publicInfo);
        service.search(List.of("浦添市"), "en");

        assertThat(service.detailToSpot("opentripmap", "W233973634", "en")).contains(301);
    }

    @Test
    void incompleteDetailsUseCachedCandidateCoordinatesAndName() {
        OpenTripMapClient client = mock(OpenTripMapClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        when(repository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0)).thenReturn(List.of());
        when(repository.findBySourceAndExternalId("opentripmap", "Q11302033")).thenReturn(Optional.empty());
        when(client.searchRadius(any(Double.class), any(Double.class), any(Integer.class), any(Integer.class)))
                .thenReturn(List.of(new OpenTripMapCandidate("Q11302033", "Koza Music Town", 5,
                        "cultural", 26.3340, 127.8050)));
        when(client.details("Q11302033")).thenReturn(Optional.of(new OpenTripMapDetails(
                "Q11302033", "", 5, null, "https://opentripmap.com/en/card/Q11302033",
                null, null, "cultural", null)));
        when(repository.saveAndFlush(any(Spot.class))).thenAnswer(invocation -> {
            Spot spot = invocation.getArgument(0);
            ReflectionTestUtils.setField(spot, "id", 302);
            return spot;
        });
        ExternalMajorSpotService service = new ExternalMajorSpotService(client, repository);

        service.search(List.of("沖縄市"), "en");
        assertThat(service.detailToSpot("opentripmap", "Q11302033", "en")).contains(302);
        org.mockito.ArgumentCaptor<Spot> saved = org.mockito.ArgumentCaptor.forClass(Spot.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Koza Music Town");
        assertThat(saved.getValue().getLatitude()).isNotNull();
        assertThat(saved.getValue().getLongitude()).isNotNull();
    }

    @Test
    void categoryFilterUsesMappedKindsAndExcludesUnknownCategory() {
        OpenTripMapClient client = mock(OpenTripMapClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        when(repository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0)).thenReturn(List.of());
        when(client.searchRadius(any(Double.class), any(Double.class), any(Integer.class), any(Integer.class)))
                .thenReturn(List.of(
                        new OpenTripMapCandidate("M1", "Museum", 5, "museum", 26.2170, 127.7195),
                        new OpenTripMapCandidate("N1", "Unknown Place", 5, "other", 26.2180, 127.7200)));

        ExternalMajorSpotService service = new ExternalMajorSpotService(client, repository);
        List<ExternalMajorCandidateView> culture = service.search(List.of("那覇市"), "ja", "文化");
        List<ExternalMajorCandidateView> unknown = service.search(List.of("那覇市"), "ja", "自然");

        assertThat(culture).extracting(ExternalMajorCandidateView::externalId).contains("M1");
        assertThat(culture).extracting(ExternalMajorCandidateView::category).doesNotContain("情報なし");
        assertThat(unknown).isEmpty();
    }

    @Test
    void externalSearchIsIndependentFromLocalRepositorySave() {
        OpenTripMapClient client = mock(OpenTripMapClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        when(repository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0)).thenReturn(List.of());
        when(client.searchRadius(any(Double.class), any(Double.class), any(Integer.class), any(Integer.class)))
                .thenReturn(List.of(new OpenTripMapCandidate(
                        "M1", "Museum", 5, "museum", 26.2170, 127.7195)));

        ExternalMajorSpotService service = new ExternalMajorSpotService(client, repository);
        assertThat(service.search(List.of("那覇市"), "ja")).hasSize(1);
        verify(repository, never()).saveAndFlush(any(Spot.class));
    }

    @Test
    void japaneseNameTranslationIsBatchedAndCachedPerExternalId() {
        OpenTripMapClient client = mock(OpenTripMapClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        GeminiClient gemini = mock(GeminiClient.class);
        when(repository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0)).thenReturn(List.of());
        when(client.searchRadius(any(Double.class), any(Double.class), any(Integer.class), any(Integer.class)))
                .thenReturn(List.of(
                        new OpenTripMapCandidate("W1", "Okinawa Churaumi Aquarium", 5,
                                "museum", 26.6943, 127.8779),
                        new OpenTripMapCandidate("W2", "Cape Manzamo", 5,
                                "historic", 26.5066, 127.8507)));
        when(gemini.generateJson(any())).thenReturn(Optional.of(
                "{\"W1\":\"沖縄美ら海水族館\",\"W2\":\"万座毛\"}"));

        ExternalMajorSpotService service = new ExternalMajorSpotService(client, repository, gemini);
        List<ExternalMajorCandidateView> first = service.search(List.of("名護市", "恩納村"), "ja");
        service.search(List.of("名護市", "恩納村"), "ja");

        assertThat(first).extracting(ExternalMajorCandidateView::name)
                .contains("沖縄美ら海水族館", "万座毛");
        verify(gemini, org.mockito.Mockito.times(1)).generateJson(any());
    }

    @Test
    void allAreaSearchIsCappedAtTwentyCandidates() {
        OpenTripMapClient client = mock(OpenTripMapClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        when(repository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0)).thenReturn(List.of());
        when(client.searchRadius(any(Double.class), any(Double.class), any(Integer.class), any(Integer.class)))
                .thenAnswer(invocation -> java.util.stream.IntStream.range(0, 4)
                        .mapToObj(i -> new OpenTripMapCandidate(
                                "W" + invocation.getArgument(0) + "-" + i, "Candidate " + i,
                                5, "museum", 26.2 + i * 0.001, 127.7))
                        .toList());

        ExternalMajorSpotService service = new ExternalMajorSpotService(client, repository);

        assertThat(service.search(OkinawaAreas.allNames(), "en")).hasSize(20);
    }

    @Test
    void searchDoesNotSaveCandidatesToRepository() {
        OpenTripMapClient client = mock(OpenTripMapClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        when(client.searchRadius(any(Double.class), any(Double.class), any(Integer.class), any(Integer.class)))
                .thenReturn(List.of(new OpenTripMapCandidate(
                        "W1", "首里城公園", 5, "historic,cultural", 26.2170, 127.7195)));

        ExternalMajorSpotService service = new ExternalMajorSpotService(client, repository);
        List<ExternalMajorCandidateView> found = service.search(List.of("那覇市"));

        assertThat(found).hasSize(1);
        assertThat(found.get(0).externalId()).isEqualTo("W1");
        verify(repository, never()).saveAndFlush(any(Spot.class));
    }

    @Test
    void detailUpsertUsesOneRowForSameSourceAndExternalId() {
        OpenTripMapClient client = mock(OpenTripMapClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        OpenTripMapDetails details = new OpenTripMapDetails(
                "W1", "首里城公園", 5, "歴史的な公園", "https://example.com/spot",
                26.2170, 127.7195, "historic,cultural", null);
        when(client.details("W1")).thenReturn(Optional.of(details));
        when(repository.findBySourceAndExternalId("opentripmap", "W1"))
                .thenReturn(Optional.empty());
        when(repository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0)).thenReturn(List.of());
        when(repository.saveAndFlush(any(Spot.class))).thenAnswer(invocation -> {
            Spot spot = invocation.getArgument(0);
            ReflectionTestUtils.setField(spot, "id", 101);
            return spot;
        });

        ExternalMajorSpotService service = new ExternalMajorSpotService(client, repository);
        Optional<Integer> id = service.detailToSpot("opentripmap", "W1");

        assertThat(id).contains(101);
        verify(repository).saveAndFlush(any(Spot.class));
    }

    @Test
    void detailUpsertReturnsExistingIdWhenExternalPairAlreadyExists() {
        OpenTripMapClient client = mock(OpenTripMapClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        Spot existing = new Spot("首里城公園", "文化", "那覇市",
                java.math.BigDecimal.valueOf(26.2170), java.math.BigDecimal.valueOf(127.7195),
                null, null, null, null);
        ReflectionTestUtils.setField(existing, "id", 101);
        when(client.details("W1")).thenReturn(Optional.of(new OpenTripMapDetails(
                "W1", "首里城公園", 5, "歴史的な公園", "https://example.com/spot",
                26.2170, 127.7195, "historic,cultural", null)));
        when(repository.findBySourceAndExternalId("opentripmap", "W1")).thenReturn(Optional.of(existing));
        when(repository.saveAndFlush(existing)).thenReturn(existing);

        ExternalMajorSpotService service = new ExternalMajorSpotService(client, repository);
        Optional<Integer> id = service.detailToSpot("opentripmap", "W1");

        assertThat(id).contains(101);
        verify(repository).saveAndFlush(existing);
    }

    @Test
    void failedDetailRefreshReturnsEmptyInsteadOfDatabaseFallback() {
        OpenTripMapClient client = mock(OpenTripMapClient.class);
        SpotRepository repository = mock(SpotRepository.class);
        when(client.details("missing")).thenReturn(Optional.empty());

        ExternalMajorSpotService service = new ExternalMajorSpotService(client, repository);

        assertThat(service.detailToSpot("opentripmap", "missing")).isEmpty();
        verify(repository, never()).saveAndFlush(any(Spot.class));
    }
}
