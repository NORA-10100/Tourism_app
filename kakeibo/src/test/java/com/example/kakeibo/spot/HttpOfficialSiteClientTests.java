package com.example.kakeibo.spot;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class HttpOfficialSiteClientTests {

    @Test
    void followsSafeRedirectAndChecksRedirectOriginRobots() {
        HttpOfficialSiteClient client = new HttpOfficialSiteClient((uri, timeout) -> {
            if (uri.getPath().equals("/robots.txt")) {
                return Optional.of(response(200, "text/plain", ""));
            }
            if (uri.getHost().equals("example.com")) {
                return Optional.of(response(302, "", "https://www.example.com/page"));
            }
            if (uri.getHost().equals("www.example.com") && uri.getPath().equals("/page")) {
                return Optional.of(response(200, "text/html",
                        "<html><body><p>営業時間 9:00-17:00</p></body></html>"));
            }
            return Optional.empty();
        });

        Optional<FetchedSitePage> page = client.fetch("https://example.com/start");

        assertThat(page).isPresent();
        assertThat(page.get().finalUrl()).isEqualTo("https://www.example.com/page");
    }

    @Test
    void rejectsRedirectToPrivateAddress() {
        HttpOfficialSiteClient client = new HttpOfficialSiteClient((uri, timeout) -> {
            if (uri.getPath().equals("/robots.txt")) return Optional.of(response(200, "text/plain", ""));
            if (uri.getHost().equals("example.com")) {
                return Optional.of(response(302, "", "http://10.0.0.1/private"));
            }
            return Optional.empty();
        });

        assertThat(client.fetch("https://example.com/start")).isEmpty();
    }

    @Test
    void timeoutOrNoResponseReturnsEmpty() {
        HttpOfficialSiteClient client = new HttpOfficialSiteClient((uri, timeout) -> {
            if (uri.getPath().equals("/robots.txt")) return Optional.of(response(200, "text/plain", ""));
            return Optional.empty();
        });

        assertThat(client.fetch("https://example.com/start")).isEmpty();
    }

    @Test
    void redirectLimitIsEnforced() {
        HttpOfficialSiteClient client = new HttpOfficialSiteClient((uri, timeout) -> {
            if (uri.getPath().equals("/robots.txt")) return Optional.of(response(200, "text/plain", ""));
            return Optional.of(response(302, "", "https://example.com/start"));
        });

        assertThat(client.fetch("https://example.com/start")).isEmpty();
    }

    private static HttpOfficialSiteClient.HttpTransportResponse response(
            int status, String contentType, String body) {
        Map<String, List<String>> headers = contentType.isBlank()
                ? Map.of("Location", List.of(body))
                : Map.of("Content-Type", List.of(contentType));
        byte[] bytes = contentType.isBlank() ? new byte[0]
                : body.getBytes(StandardCharsets.UTF_8);
        if (status >= 300 && status < 400) {
            headers = Map.of("Location", List.of(body));
        }
        return new HttpOfficialSiteClient.HttpTransportResponse(status, headers, bytes);
    }
}
