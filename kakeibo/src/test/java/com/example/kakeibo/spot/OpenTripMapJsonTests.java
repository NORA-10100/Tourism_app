package com.example.kakeibo.spot;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OpenTripMapJsonTests {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    @Test
    void parsesRadiusFeatureCollectionFromOfficialFormat() throws Exception {
        List<OpenTripMapCandidate> candidates = OpenTripMapJson.parseRadius(fixture("opentripmap-radius.json"));

        assertThat(candidates).hasSize(3);
        OpenTripMapCandidate first = candidates.get(0);
        assertThat(first.xid()).isEqualTo("W123");
        assertThat(first.name()).isEqualTo("Shuri Castle");
        assertThat(first.rate()).isEqualTo(6);
        assertThat(first.kinds()).contains("historic");
        // GeoJSON の coordinates は [lon, lat] の順。
        assertThat(first.latitude()).isEqualTo(26.2172);
        assertThat(first.longitude()).isEqualTo(127.7198);
    }

    @Test
    void parsesDetailExtractSourceUrlAndRate() throws Exception {
        Optional<OpenTripMapDetails> details = OpenTripMapJson.parseDetails(fixture("opentripmap-detail.json"));

        assertThat(details).isPresent();
        assertThat(details.get().xid()).isEqualTo("W123");
        assertThat(details.get().name()).isEqualTo("Shuri Castle");
        assertThat(details.get().rate()).isEqualTo(6);
        assertThat(details.get().extract()).contains("Ryukyuan gusuku castle");
        assertThat(details.get().sourceUrl()).isEqualTo("https://en.wikipedia.org/wiki/Shuri_Castle");
    }

    @Test
    void detailFallsBackToOpenTripMapCardUrlWhenWikipediaIsMissing() throws Exception {
        JsonNode root = MAPPER.readTree("""
                {
                  "xid": "N999",
                  "name": "Local Spot",
                  "rate": 2,
                  "wikipedia_extracts": { "text": "An English description." }
                }
                """);

        Optional<OpenTripMapDetails> details = OpenTripMapJson.parseDetails(root);

        assertThat(details).isPresent();
        assertThat(details.get().sourceUrl()).isEqualTo("https://opentripmap.com/en/card/N999");
    }

    @Test
    void ignoresResponseWithoutFeatures() throws Exception {
        JsonNode root = MAPPER.readTree("{\"error\": \"rate limit\"}");

        assertThat(OpenTripMapJson.parseRadius(root)).isEmpty();
        assertThat(OpenTripMapJson.parseDetails(root)).isEmpty();
    }

    private static JsonNode fixture(String name) throws Exception {
        try (InputStream input = OpenTripMapJsonTests.class.getResourceAsStream("/fixtures/" + name)) {
            assertThat(input).as("fixture %s", name).isNotNull();
            return MAPPER.readTree(input);
        }
    }
}
