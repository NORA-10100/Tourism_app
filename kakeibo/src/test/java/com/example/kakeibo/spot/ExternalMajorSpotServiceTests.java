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
