package com.example.kakeibo.spot;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class OpenTripMapSpotMatcherTests {

    private final OpenTripMapSpotMatcher matcher = new OpenTripMapSpotMatcher();

    @Test
    void adoptsNameMatchingCandidateInsteadOfNearestUnrelatedSpot() {
        Spot shuri = spot(1, "{\"ja\":\"首里城公園\",\"en\":\"Shuri Castle Park\"}",
                "26.217000", "127.719700");
        OpenTripMapCandidate museum = candidate("N456", "Okinawa Prefectural Museum",
                26.2168, 127.7198); // 約22m
        OpenTripMapCandidate castle = candidate("W123", "Shuri Castle",
                26.2172, 127.7198); // 約22m

        Optional<OpenTripMapSpotMatcher.Match> result = matcher.match(
                shuri, List.of(museum, castle), 500);

        assertThat(result).isPresent();
        assertThat(result.get().candidate().xid()).isEqualTo("W123");
        assertThat(result.get().candidate().name()).isEqualTo("Shuri Castle");
        assertThat(result.get().distanceMeters()).isLessThan(100);
    }

    @Test
    void ranksAllMatchingCandidatesBySimilarityThenDistance() {
        Spot shuri = spot(1, "{\"ja\":\"首里城公園\",\"en\":\"Shuri Castle Park\"}",
                "26.217000", "127.719700");
        OpenTripMapCandidate farther = candidate("W123", "Shuri Castle",
                26.2175, 127.7198);
        OpenTripMapCandidate nearer = candidate("W124", "Shuri Castle",
                26.2171, 127.7198);
        OpenTripMapCandidate unrelated = candidate("N456", "Okinawa Prefectural Museum",
                26.2168, 127.7198);

        List<OpenTripMapSpotMatcher.Match> ranked = matcher.rankedMatches(
                shuri, List.of(farther, unrelated, nearer), 500);

        assertThat(ranked).extracting(match -> match.candidate().xid())
                .containsExactly("W124", "W123");
    }

    @Test
    void returnsEmptyWhenOnlyUnrelatedNamesExist() {
        Spot shuri = spot(1, "{\"ja\":\"首里城公園\",\"en\":\"Shuri Castle Park\"}",
                "26.217000", "127.719700");
        List<OpenTripMapCandidate> candidates = List.of(
                candidate("N456", "Okinawa Prefectural Museum", 26.2168, 127.7198),
                candidate("N789", "Shuri Ryusen", 26.2172, 127.7200));

        assertThat(matcher.match(shuri, candidates, 500)).isEmpty();
    }

    @Test
    void rejectsNameMatchOutsideTheRadius() {
        Spot shuri = spot(1, "{\"ja\":\"首里城公園\",\"en\":\"Shuri Castle Park\"}",
                "26.217000", "127.719700");
        OpenTripMapCandidate farCastle = candidate("W123", "Shuri Castle",
                26.2300, 127.7198); // 約1.4km

        assertThat(matcher.match(shuri, List.of(farCastle), 500)).isEmpty();
    }

    @Test
    void verifiesDetailNameAsWell() {
        Spot shuri = spot(1, "{\"ja\":\"首里城公園\",\"en\":\"Shuri Castle Park\"}",
                "26.217000", "127.719700");

        assertThat(matcher.namesMatch(shuri, "Shuri Castle")).isTrue();
        assertThat(matcher.namesMatch(shuri, "Okinawa Prefectural Museum")).isFalse();
    }

    @Test
    void acceptsSimilarNameWithExtraTokens() {
        Spot bise = spot(4, "{\"ja\":\"備瀬のフクギ並木\",\"en\":\"Bise Fukugi Tree Road\"}",
                "26.705000", "127.879000");
        OpenTripMapCandidate candidate = candidate("W555", "Bise no Fukugi Tree Road",
                26.7051, 127.8791);

        Optional<OpenTripMapSpotMatcher.Match> result = matcher.match(bise, List.of(candidate), 500);

        assertThat(result).isPresent();
        assertThat(result.get().candidate().xid()).isEqualTo("W555");
    }

    private static Spot spot(int id, String names, String latitude, String longitude) {
        Spot spot = new Spot(names, "文化", "那覇市", "major", "outdoor",
                new BigDecimal(latitude), new BigDecimal(longitude), null, null,
                "desc", "review", 30, new BigDecimal("4.5"));
        ReflectionTestUtils.setField(spot, "id", id);
        return spot;
    }

    private static OpenTripMapCandidate candidate(String xid, String name, double lat, double lon) {
        return new OpenTripMapCandidate(xid, name, 5, "interesting_places", lat, lon);
    }
}
