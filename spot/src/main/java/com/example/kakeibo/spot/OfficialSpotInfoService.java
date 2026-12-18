package com.example.kakeibo.spot;

import java.net.URI;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.LocalDateTime;
import java.util.Locale;

import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class OfficialSpotInfoService {

    private final OfficialSiteHttpClient httpClient;
    private final GeminiClient geminiClient;
    private final PublicSpotInfoClient publicClient;
    private final SpotRepository spotRepository;
    private final ObjectMapper objectMapper;

    public OfficialSpotInfoService(OfficialSiteHttpClient httpClient, GeminiClient geminiClient,
            PublicSpotInfoClient publicClient, SpotRepository spotRepository, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.geminiClient = geminiClient;
        this.publicClient = publicClient;
        this.spotRepository = spotRepository;
        this.objectMapper = objectMapper;
    }

    public void refresh(Spot spot) {
        if (spot == null) return;
        LocalDateTime fetched = spot.getOfficialInfoFetchedAt();
        if (fetched != null && fetched.isAfter(LocalDateTime.now().minusDays(7))
                && spot.getOfficialInfoQuote() != null && !spot.getOfficialInfoQuote().isBlank()) {
            return;
        }
        String officialUrl = spot.getOfficialSiteUrl();
        if (safeHttpUrl(officialUrl)) {
            try {
                URI uri = URI.create(officialUrl);
                String robots = httpClient.robotsTxt(origin(uri)).orElse("");
                if (!robotsDisallow(robots, uri.getPath().isBlank() ? "/" : uri.getPath())) {
                    var page = httpClient.fetch(officialUrl);
                    if (page.isPresent() && page.get().contentType() != null
                            && page.get().contentType().toLowerCase(Locale.ROOT).contains("text/html")) {
                        if (extractOfficial(spot, page.get())) {
                            spotRepository.saveAndFlush(spot);
                            return;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        publicClient.lookup(spot.getName(), spot.getArea()).ifPresent(info -> {
            spot.setOfficialInfoSourceUrl(info.sourceUrl());
            spot.setOfficialInfoQuote(info.quote());
            spot.setOfficialInfoFetchedAt(LocalDateTime.now());
            spotRepository.saveAndFlush(spot);
        });
    }

    private boolean extractOfficial(Spot spot, FetchedSitePage page) {
        String text = stripHtml(page.text());
        String prompt = "Extract opening_hours and access from the text only. "
                + "Return JSON {\"opening_hours\":\"...\",\"access\":\"...\",\"quote\":\"...\"}. "
                + "quote must be copied verbatim from the text. If absent use empty. Text:\n" + text;
        var generated = geminiClient.generateJson(prompt);
        if (generated.isEmpty()) return false;
        try {
            String json = generated.get().trim();
            if (json.startsWith("```")) json = json.replaceAll("(?s)^```(?:json)?\\s*", "").replaceAll("\\s*```$", "");
            JsonNode root = objectMapper.readTree(json);
            String quote = root.path("quote").asText("").trim();
            if (quote.isBlank() || !normalize(text).contains(normalize(quote))) return false;
            String hours = root.path("opening_hours").asText("").trim();
            String access = root.path("access").asText("").trim();
            if (!hours.isBlank()) spot.setBusinessHours(hours);
            if (!access.isBlank()) spot.setAccessInfo(access);
            spot.setOfficialInfoSourceUrl(page.finalUrl());
            spot.setOfficialInfoQuote(quote);
            spot.setOfficialInfoFetchedAt(LocalDateTime.now());
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static boolean safeHttpUrl(String value) {
        if (value == null) return false;
        String trimmed = value.trim();
        try {
            URI uri = URI.create(trimmed);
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

    static boolean robotsDisallow(String robots, String path) {
        boolean applies = false;
        for (String line : robots.split("\\R")) {
            String trimmed = line.split("#", 2)[0].trim();
            if (trimmed.isEmpty()) continue;
            int colon = trimmed.indexOf(':');
            if (colon < 0) continue;
            String key = trimmed.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String value = trimmed.substring(colon + 1).trim();
            if ("user-agent".equals(key)) applies = "*".equals(value);
            if (applies && "disallow".equals(key) && !value.isEmpty()
                    && ("/".equals(value) || path.startsWith(value))) return true;
        }
        return false;
    }

    private static String origin(URI uri) {
        return uri.getScheme() + "://" + uri.getAuthority();
    }

    private static String stripHtml(String html) {
        if (html == null) return "";
        return html.replaceAll("(?is)<script.*?</script>|<style.*?</style>", " ")
                .replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
    }

    private static String normalize(String value) {
        return value == null ? "" : value.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }
}
