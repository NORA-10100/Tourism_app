package com.example.kakeibo.spot;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import tools.jackson.databind.JsonNode;

/**
 * OpenTripMap API の HTTP クライアントです。
 *
 * <p>キー未設定時は外部へ接続しません。結果は有効期限付きでキャッシュし、同じ地点の再検索で
 * 無料枠を消費しないようにします。ログには API キーを含む URL を出しません。</p>
 */
@Service
public class HttpOpenTripMapClient implements OpenTripMapClient {

    private static final Logger logger = LoggerFactory.getLogger(HttpOpenTripMapClient.class);

    private final OpenTripMapProperties properties;
    private final RestClient restClient;
    private final ExpiringCache<RadiusKey, List<OpenTripMapCandidate>> radiusCache;
    private final ExpiringCache<String, Optional<OpenTripMapDetails>> detailCache;

    @Autowired
    public HttpOpenTripMapClient(OpenTripMapProperties properties) {
        this(properties, createRestClient());
    }

    HttpOpenTripMapClient(OpenTripMapProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
        Duration ttl = Duration.ofMinutes(Math.max(1, properties.cacheTtlMinutes()));
        this.radiusCache = new ExpiringCache<>(ttl, 500);
        this.detailCache = new ExpiringCache<>(ttl, 500);
    }

    @Override
    public List<OpenTripMapCandidate> searchRadius(double latitude, double longitude,
            int radiusMeters, int limit) {
        if (!properties.configured()) {
            return List.of();
        }
        RadiusKey key = new RadiusKey(round(latitude), round(longitude), radiusMeters, limit);
        return radiusCache.getOrLoad(key,
                () -> loadRadius(latitude, longitude, radiusMeters, limit));
    }

    @Override
    public Optional<OpenTripMapDetails> details(String xid) {
        if (!properties.configured()) {
            return Optional.empty();
        }
        String normalized = xid == null ? "" : xid.trim();
        if (normalized.isEmpty()) {
            return Optional.empty();
        }
        return detailCache.getOrLoad(normalized, () -> loadDetails(normalized));
    }

    String radiusUri(double latitude, double longitude, int radiusMeters, int limit) {
        return UriComponentsBuilder.fromUriString(properties.baseUrl())
                .path("/places/radius")
                .queryParam("radius", radiusMeters)
                .queryParam("lon", longitude)
                .queryParam("lat", latitude)
                .queryParam("limit", limit)
                .queryParam("apikey", properties.apiKey())
                .build().encode().toUriString();
    }

    String detailsUri(String xid) {
        return UriComponentsBuilder.fromUriString(properties.baseUrl())
                .path("/places/xid/{xid}")
                .queryParam("apikey", properties.apiKey())
                .buildAndExpand(xid).encode().toUriString();
    }

    private List<OpenTripMapCandidate> loadRadius(double latitude, double longitude,
            int radiusMeters, int limit) {
        try {
            JsonNode response = restClient.get()
                    .uri(radiusUri(latitude, longitude, radiusMeters, limit))
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(JsonNode.class);
            return OpenTripMapJson.parseRadius(response);
        } catch (RestClientResponseException e) {
            logger.warn("OpenTripMap radius search failed with status {}",
                    e.getStatusCode().value());
            return List.of();
        } catch (Exception e) {
            logger.warn("OpenTripMap radius search failed: {}", e.getClass().getSimpleName());
            return List.of();
        }
    }

    private Optional<OpenTripMapDetails> loadDetails(String xid) {
        try {
            JsonNode response = restClient.get()
                    .uri(detailsUri(xid))
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(JsonNode.class);
            return OpenTripMapJson.parseDetails(response);
        } catch (RestClientResponseException e) {
            logger.warn("OpenTripMap details failed for xid {} with status {}",
                    xid, e.getStatusCode().value());
            return Optional.empty();
        } catch (Exception e) {
            logger.warn("OpenTripMap details failed for xid {}: {}",
                    xid, e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private static RestClient createRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(8));
        return RestClient.builder().requestFactory(requestFactory).build();
    }

    private static double round(double value) {
        return Math.round(value * 100_000.0) / 100_000.0;
    }

    private record RadiusKey(double latitude, double longitude, int radiusMeters, int limit) {
    }
}
