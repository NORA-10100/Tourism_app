package com.example.kakeibo.spot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class HttpClientTests {

    @Test
    void openTripMapClientParsesRadiusAndDetailFromSampleJson() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenTripMapProperties properties = new OpenTripMapProperties(
                "unit-test-key", "https://api.opentripmap.com/0.1/en", 500, 1000, 10, 60);
        HttpOpenTripMapClient client = new HttpOpenTripMapClient(properties, builder.build());

        server.expect(requestTo(Matchers.startsWith(
                        "https://api.opentripmap.com/0.1/en/places/radius?")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(fixture("opentripmap-radius.json"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(Matchers.startsWith(
                        "https://api.opentripmap.com/0.1/en/places/xid/W123?")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(fixture("opentripmap-detail.json"), MediaType.APPLICATION_JSON));

        var candidates = client.searchRadius(26.217, 127.7197, 500, 10);
        Optional<OpenTripMapDetails> details = client.details("W123");

        assertThat(candidates).hasSize(3);
        assertThat(candidates.get(0).xid()).isEqualTo("W123");
        assertThat(details).isPresent();
        assertThat(details.get().sourceUrl()).isEqualTo("https://en.wikipedia.org/wiki/Shuri_Castle");
        server.verify();
    }

    @Test
    void geminiClientParsesGenerateContentResponseFromSampleJson() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GeminiProperties properties = new GeminiProperties(
                "unit-test-key", "gemini-2.5-flash-lite",
                "https://generativelanguage.googleapis.com/v1beta", 5, 60);
        HttpGeminiClient client = new HttpGeminiClient(properties, builder.build());

        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/"
                        + "gemini-2.5-flash-lite:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "unit-test-key"))
                .andRespond(withSuccess(fixture("gemini-response.json"), MediaType.APPLICATION_JSON));

        Optional<String> text = client.generateJson("prompt");

        assertThat(text).isPresent();
        assertThat(GeminiProposalParser.parseReasons(text.get())).containsKey(1);
        server.verify();
    }

    @Test
    void geminiClientReturnsEmptyOnQuotaError() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GeminiProperties properties = new GeminiProperties(
                "unit-test-key", "gemini-2.5-flash-lite",
                "https://generativelanguage.googleapis.com/v1beta", 5, 60);
        HttpGeminiClient client = new HttpGeminiClient(properties, builder.build());

        server.expect(requestTo(Matchers.containsString(":generateContent")))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"code\":429,\"status\":\"RESOURCE_EXHAUSTED\"}}"));

        assertThat(client.generateJson("prompt")).isEmpty();
        server.verify();
    }

    private static String fixture(String name) throws Exception {
        try (InputStream input = HttpClientTests.class.getResourceAsStream("/fixtures/" + name)) {
            assertThat(input).as("fixture %s", name).isNotNull();
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
