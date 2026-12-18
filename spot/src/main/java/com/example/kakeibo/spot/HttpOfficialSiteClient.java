package com.example.kakeibo.spot;

import java.net.URI;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

@Component
public class HttpOfficialSiteClient implements OfficialSiteHttpClient {

    public static final int MAX_REDIRECTS = 5;
    public static final int MAX_RESPONSE_BYTES = 2_000_000;
    public static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    public static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

    public interface Transport {
        Optional<HttpTransportResponse> send(URI uri, Duration readTimeout);
    }

    public record HttpTransportResponse(int status, Map<String, List<String>> headers, byte[] body) {
        public String header(String name) {
            return headers.entrySet().stream()
                    .filter(entry -> entry.getKey().equalsIgnoreCase(name))
                    .flatMap(entry -> entry.getValue().stream())
                    .findFirst().orElse("");
        }
    }

    private final Transport transport;

    public HttpOfficialSiteClient() {
        this(HttpOfficialSiteClient::send);
    }

    HttpOfficialSiteClient(Transport transport) {
        this.transport = transport;
    }

    @Override
    public Optional<String> robotsTxt(String origin) {
        if (!safeHttpUrl(origin)) return Optional.empty();
        URI uri = URI.create(origin + "/robots.txt");
        if (!safeHttpUrl(uri.toString())) return Optional.empty();
        return transport.send(uri, READ_TIMEOUT)
                .filter(response -> response.status() >= 200 && response.status() < 300)
                .filter(response -> response.body() != null)
                .map(response -> new String(response.body(), java.nio.charset.StandardCharsets.UTF_8));
    }

    @Override
    public Optional<FetchedSitePage> fetch(String url) {
        URI current;
        try {
            current = URI.create(url);
        } catch (Exception e) {
            return Optional.empty();
        }
        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            if (!safeHttpUrl(current.toString())) return Optional.empty();
            String origin = current.getScheme() + "://" + current.getAuthority();
            Optional<String> robots = robotsTxt(origin);
            String path = current.getRawPath() == null || current.getRawPath().isBlank()
                    ? "/" : current.getRawPath();
            if (robots.isPresent() && OfficialSpotInfoService.robotsDisallow(robots.get(), path)) {
                return Optional.empty();
            }
            Optional<HttpTransportResponse> sent = transport.send(current, READ_TIMEOUT);
            if (sent.isEmpty()) return Optional.empty();
            HttpTransportResponse response = sent.get();
            if (response.status() >= 300 && response.status() < 400) {
                String location = response.header("Location");
                if (location.isBlank() || redirectCount == MAX_REDIRECTS) return Optional.empty();
                try {
                    current = current.resolve(location);
                    continue;
                } catch (Exception e) {
                    return Optional.empty();
                }
            }
            if (response.status() < 200 || response.status() >= 300
                    || response.body() == null || response.body().length > MAX_RESPONSE_BYTES) {
                return Optional.empty();
            }
            String contentType = response.header("Content-Type").toLowerCase(Locale.ROOT);
            if (!contentType.contains("text/html") && !contentType.contains("application/xhtml+xml")) {
                return Optional.empty();
            }
            return Optional.of(new FetchedSitePage(current.toString(), contentType,
                    new String(response.body(), java.nio.charset.StandardCharsets.UTF_8)));
        }
        return Optional.empty();
    }

    public static boolean safeHttpUrl(String value) {
        if (value == null) return false;
        try {
            URI uri = URI.create(value.trim());
            if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) return false;
            if (uri.getHost() == null || uri.getUserInfo() != null) return false;
            String host = uri.getHost();
            if ("localhost".equalsIgnoreCase(host) || host.endsWith(".localhost")) return false;
            InetAddress address = InetAddress.getByName(host);
            return !address.isLoopbackAddress() && !address.isAnyLocalAddress()
                    && !address.isLinkLocalAddress() && !address.isSiteLocalAddress()
                    && !address.isMulticastAddress();
        } catch (IllegalArgumentException | UnknownHostException | SecurityException e) {
            return false;
        }
    }

    private static Optional<HttpTransportResponse> send(URI uri, Duration readTimeout) {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .connectTimeout(CONNECT_TIMEOUT)
                    .build();
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(readTimeout)
                    .GET()
                    .build();
            HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            return Optional.of(new HttpTransportResponse(response.statusCode(),
                    response.headers().map(), response.body()));
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}
