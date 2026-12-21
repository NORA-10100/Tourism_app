package com.example.kakeibo.spot;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class HttpPublicSpotInfoClient implements PublicSpotInfoClient {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public HttpPublicSpotInfoClient(ObjectMapper objectMapper) {
        this.restClient = RestClient.create();
        this.objectMapper = objectMapper;
    }

    @Override
    public Optional<PublicSpotInfo> lookup(String name, String area) {
        Optional<PublicSpotInfo> wikipedia = wikipedia(name, area);
        if (wikipedia.isPresent()) return wikipedia;

        Optional<String> officialUrl = wikidataOfficialUrl(name, area);
        if (officialUrl.isPresent()) {
            return Optional.of(new PublicSpotInfo(officialUrl.get(), "Wikidata P856", officialUrl.get(), officialUrl.get()));
        }

        Optional<PublicSpotInfo> wikivoyage = wikivoyage(name, area);
        if (wikivoyage.isPresent()) return wikivoyage;

        return openStreetMap(name, area);
    }

    private Optional<PublicSpotInfo> wikipedia(String name, String area) {
        try {
            String query = encode(name + " " + area);
            String response = get("https://ja.wikipedia.org/w/api.php?action=query&list=search&format=json&utf8=1&srsearch=" + query);
            JsonNode search = objectMapper.readTree(response).path("query").path("search");
            if (!search.isArray() || search.isEmpty()) return Optional.empty();
            String title = search.get(0).path("title").asText("");
            if (title.isBlank()) return Optional.empty();
            String pageUrl = "https://ja.wikipedia.org/wiki/" + encode(title.replace(' ', '_'));
            String summary = get("https://ja.wikipedia.org/api/rest_v1/page/summary/" + encode(title.replace(' ', '_')));
            JsonNode summaryJson = objectMapper.readTree(summary);
            String text = summaryJson.path("extract").asText("");
            String imageUrl = summaryJson.path("thumbnail").path("source").asText("");
            return text.isBlank() ? Optional.empty()
                    : Optional.of(new PublicSpotInfo(pageUrl, "Wikipedia", text, text,
                            imageUrl.isBlank() ? null : imageUrl, pageUrl,
                            "Wikipedia/Wikimedia（ライセンス要確認）"));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private Optional<String> wikidataOfficialUrl(String name, String area) {
        try {
            String response = get("https://www.wikidata.org/w/api.php?action=wbsearchentities&search="
                    + encode(name + " " + area) + "&language=ja&format=json");
            JsonNode results = objectMapper.readTree(response).path("search");
            if (!results.isArray() || results.isEmpty()) return Optional.empty();
            String qid = results.get(0).path("id").asText("");
            if (qid.isBlank()) return Optional.empty();
            String entity = get("https://www.wikidata.org/w/api.php?action=wbgetentities&ids="
                    + encode(qid) + "&props=claims&format=json");
            JsonNode claims = objectMapper.readTree(entity).path("entities").path(qid).path("claims").path("P856");
            if (!claims.isArray()) return Optional.empty();
            for (JsonNode claim : claims) {
                String url = claim.path("mainsnak").path("datavalue").path("value").asText("");
                if (!url.isBlank()) return Optional.of(url);
            }
            return Optional.empty();
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private Optional<PublicSpotInfo> wikivoyage(String name, String area) {
        try {
            String query = encode(name + " " + area);
            String response = get("https://ja.wikivoyage.org/w/api.php?action=query&list=search&format=json&utf8=1&srsearch=" + query);
            JsonNode search = objectMapper.readTree(response).path("query").path("search");
            if (!search.isArray() || search.isEmpty()) return Optional.empty();
            String title = search.get(0).path("title").asText("");
            if (title.isBlank()) return Optional.empty();
            String pageUrl = "https://ja.wikivoyage.org/wiki/" + encode(title.replace(' ', '_'));
            String extract = get("https://ja.wikivoyage.org/w/api.php?action=query&prop=extracts&explaintext=1&titles="
                    + encode(title) + "&format=json");
            JsonNode pages = objectMapper.readTree(extract).path("query").path("pages");
            if (!pages.isObject()) return Optional.empty();
            for (JsonNode page : pages) {
                String text = page.path("extract").asText("");
                if (!text.isBlank()) return Optional.of(new PublicSpotInfo(pageUrl, "Wikivoyage", text, text));
            }
            return Optional.empty();
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private Optional<PublicSpotInfo> openStreetMap(String name, String area) {
        try {
            String response = get("https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&extratags=1&namedetails=1&q="
                    + encode(name + " " + area));
            JsonNode results = objectMapper.readTree(response);
            if (!results.isArray() || results.isEmpty()) return Optional.empty();
            for (JsonNode result : results) {
                JsonNode extratags = result.path("extratags");
                String website = extratags.path("website").asText("");
                if (website.isBlank()) website = extratags.path("contact:website").asText("");
                String hours = extratags.path("opening_hours").asText("");
                if (!website.isBlank() || !hours.isBlank()) {
                    String sourceUrl = "https://www.openstreetmap.org/" + result.path("osm_type").asText("node")
                            + "/" + result.path("osm_id").asText("");
                    String text = (hours.isBlank() ? "" : "営業時間: " + hours + " ")
                            + (website.isBlank() ? "" : "公式サイト: " + website);
                    return Optional.of(new PublicSpotInfo(sourceUrl, "OpenStreetMap", text, text));
                }
            }
            return Optional.empty();
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private String get(String uri) {
        return restClient.get().uri(uri).retrieve().body(String.class);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
