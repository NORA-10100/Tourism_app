package com.example.kakeibo.spot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class ExternalMajorSpotServiceTests {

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
        verifyNoInteractions(repository);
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
