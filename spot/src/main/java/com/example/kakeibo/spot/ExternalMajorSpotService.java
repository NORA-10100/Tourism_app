package com.example.kakeibo.spot;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

@Service
public class ExternalMajorSpotService {

    private final OpenTripMapClient openTripMap;
    private final SpotRepository spotRepository;
    private final GeminiClient geminiClient;
    private final PublicSpotInfoClient publicSpotInfoClient;
    private final ConcurrentHashMap<String, String> japaneseNameCache = new ConcurrentHashMap<>();

    public ExternalMajorSpotService(OpenTripMapClient openTripMap, SpotRepository spotRepository) {
        this(openTripMap, spotRepository, null, null);
    }

    @Autowired
    public ExternalMajorSpotService(OpenTripMapClient openTripMap, SpotRepository spotRepository,
            GeminiClient geminiClient) {
        this(openTripMap, spotRepository, geminiClient, null);
    }

    public ExternalMajorSpotService(OpenTripMapClient openTripMap, SpotRepository spotRepository,
            GeminiClient geminiClient, PublicSpotInfoClient publicSpotInfoClient) {
        this.openTripMap = openTripMap;
        this.spotRepository = spotRepository;
        this.geminiClient = geminiClient;
        this.publicSpotInfoClient = publicSpotInfoClient;
    }

    public List<ExternalMajorCandidateView> search(List<String> selectedAreas) {
        return search(selectedAreas, "ja");
    }

    public List<ExternalMajorCandidateView> search(List<String> selectedAreas, String language) {
        return search(selectedAreas, language, "");
    }

    public List<ExternalMajorCandidateView> search(List<String> selectedAreas, String language,
            String categoryCondition) {
        List<OkinawaArea> areas = selectedAreas == null || selectedAreas.isEmpty()
                ? OkinawaAreas.all()
                : selectedAreas.stream().map(OkinawaAreas::find).flatMap(Optional::stream).toList();
        if (areas.isEmpty()) {
            return List.of();
        }
        int perAreaLimit = areas.size() >= 20 ? 4 : areas.size() >= 10 ? 6 : 8;
        Map<String, ExternalMajorCandidateView> deduplicated = new LinkedHashMap<>();
        for (OkinawaArea area : areas) {
            for (OpenTripMapCandidate candidate : openTripMap.searchRadius(
                    area.centerLatitude(), area.centerLongitude(), area.radiusMeters(), perAreaLimit)) {
                if (candidate == null || candidate.xid() == null || candidate.xid().isBlank()
                        || candidate.name() == null || candidate.name().isBlank()
                        || candidate.latitude() == null || candidate.longitude() == null) {
                    continue;
                }
                OkinawaAreas.NearestArea nearest = OkinawaAreas.nearestArea(
                        candidate.latitude(), candidate.longitude(), areas.stream().map(OkinawaArea::name).toList()).orElse(null);
                if (nearest == null) {
                    continue;
                }
                String mappedCategory = category(candidate.kinds());
                if (categoryCondition != null && !categoryCondition.isBlank()
                        && ("情報なし".equals(mappedCategory) || !categoryCondition.equals(mappedCategory))) {
                    continue;
                }
                ExternalMajorCandidateView view = new ExternalMajorCandidateView(
                        "opentripmap", candidate.xid(), candidate.name(), nearest.area().name(),
                        mappedCategory, candidate.latitude(), candidate.longitude(), candidate.rate(),
                        "https://opentripmap.com/en/card/" + candidate.xid(),
                        nearest.distanceKm(), null,
                        List.of("スコア評価対象外（外部候補のため、公開条件への一致を確認できません）"),
                        photo(candidate.name(), nearest.area().name()).imageUrl(),
                        photo(candidate.name(), nearest.area().name()).imageSourceUrl(),
                        photo(candidate.name(), nearest.area().name()).license());
                deduplicated.putIfAbsent(candidate.xid(), view);
            }
        }
        List<ExternalMajorCandidateView> result = new ArrayList<>(deduplicated.values());
        if ("ja".equals(language)) {
            translateNames(result);
            for (int i = 0; i < result.size(); i++) {
                ExternalMajorCandidateView view = result.get(i);
                String translated = japaneseNameCache.get(view.externalId());
                if (translated != null && !translated.isBlank()) {
                    result.set(i, new ExternalMajorCandidateView(view.source(), view.externalId(), translated,
                            view.area(), view.category(), view.latitude(), view.longitude(), view.rate(),
                            view.sourceUrl(), view.distanceKm(), view.score(), view.reasons()));
                }
            }
        }
        result.removeIf(view -> hasNearbyDatabaseSpot(view));
        result.sort(Comparator.comparingInt((ExternalMajorCandidateView view) -> view.rate() == null ? 0 : view.rate()).reversed()
                .thenComparing(ExternalMajorCandidateView::name));
        int globalLimit = 20;
        return result.size() > globalLimit ? result.subList(0, globalLimit) : List.copyOf(result);
    }

    private void translateNames(List<ExternalMajorCandidateView> views) {
        if (geminiClient == null) return;
        List<ExternalMajorCandidateView> uncached = views.stream()
                .filter(view -> !japaneseNameCache.containsKey(view.externalId()))
                .toList();
        if (uncached.isEmpty()) {
            return;
        }
        StringBuilder prompt = new StringBuilder(
                "Translate these Okinawa place names to established Japanese proper names. "
                + "If unsure, return the original exactly. Return JSON object with external_id keys and Japanese names only.\n");
        uncached.forEach(view -> prompt.append(view.externalId()).append("=").append(view.name()).append("\n"));
        geminiClient.generateJson(prompt.toString()).ifPresent(json -> {
            try {
                String cleaned = json.trim();
                if (cleaned.startsWith("```")) cleaned = cleaned.replaceAll("(?s)^```(?:json)?\\s*", "").replaceAll("\\s*```$", "");
                tools.jackson.databind.JsonNode root = new tools.jackson.databind.ObjectMapper().readTree(cleaned);
                if (!root.isObject()) return;
                root.properties().forEach(entry -> {
                    String translated = entry.getValue().asText("");
                    if (!translated.isBlank()) japaneseNameCache.put(entry.getKey(), translated);
                });
            } catch (Exception ignored) {
            }
        });
    }

    private boolean hasNearbyDatabaseSpot(ExternalMajorCandidateView view) {
        if (spotRepository == null || view.latitude() == null || view.longitude() == null) return false;
        return spotRepository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0).stream()
                .filter(spot -> spot.getLatitude() != null && spot.getLongitude() != null)
                .anyMatch(spot -> distanceKm(spot.getLatitude().doubleValue(), spot.getLongitude().doubleValue(),
                        view.latitude(), view.longitude()) <= 1.0);
    }

    public Optional<Integer> detailToSpot(String source, String externalId) {
        return detailToSpot(source, externalId, "ja");
    }

    public Optional<Integer> detailToSpot(String source, String externalId, String language) {
        if (!"opentripmap".equals(source) || externalId == null || externalId.isBlank()) {
            return Optional.empty();
        }
        Optional<OpenTripMapDetails> details = openTripMap.details(externalId.trim());
        if (details.isEmpty()) {
            return Optional.empty();
        }
        OpenTripMapDetails found = details.get();
        if (found.latitude() == null || found.longitude() == null || found.name() == null
                || found.name().isBlank()) {
            return Optional.empty();
        }
        PublicSpotInfo photo = photo(found.name(), nearestArea(found.latitude(), found.longitude()));
        String displayNameCandidate = found.name();
        if ("ja".equals(language)) {
            translateName(found.xid(), found.name());
            displayNameCandidate = japaneseNameCache.getOrDefault(found.xid(), found.name());
        }
        final String displayName = displayNameCandidate;
        Optional<Spot> existing = spotRepository.findBySourceAndExternalId("opentripmap", externalId);
        if (existing.isEmpty()) {
            List<Spot> nearby = spotRepository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0);
            existing = nearby.stream()
                    .filter(spot -> spot.getLatitude() != null && spot.getLongitude() != null)
                    .filter(spot -> normalize(spot.getName()).equals(normalize(found.name()))
                            || distanceKm(spot.getLatitude().doubleValue(), spot.getLongitude().doubleValue(),
                                    found.latitude(), found.longitude()) <= 1.0)
                    .min(Comparator.comparingDouble(spot -> distanceKm(
                            spot.getLatitude().doubleValue(), spot.getLongitude().doubleValue(),
                            found.latitude(), found.longitude())));
        }
        Spot spot = existing.orElseGet(() -> new Spot(
                displayName, category(found.kinds()), nearestArea(found.latitude(), found.longitude()),
                BigDecimal.valueOf(found.latitude()), BigDecimal.valueOf(found.longitude()),
                null, null, null, null));
        spot.setSpotType("major");
        spot.setDescription(blankToNull(found.extract()));
        spot.setOfficialSiteUrl(blankToNull(found.officialSiteUrl()));
        spot.setSource("opentripmap");
        spot.setExternalId(externalId);
        spot.setSourceUrl(blankToNull(found.sourceUrl()));
        spot.setPopularityRate(found.rate());
        spot.setCategory(category(found.kinds()));
        spot.setImageUrl(photo.imageUrl());
        spot.setImageSourceUrl(photo.imageSourceUrl());
        spot.setImageLicense(photo.license());
        if (found.latitude() != null && found.longitude() != null) {
            spot.setLatitude(BigDecimal.valueOf(found.latitude()));
            spot.setLongitude(BigDecimal.valueOf(found.longitude()));
        }
        OkinawaAreas.nearestArea(found.latitude(), found.longitude(), OkinawaAreas.allNames())
                .ifPresent(nearest -> spot.setArea(nearest.area().name()));
        return Optional.ofNullable(spotRepository.saveAndFlush(spot).getId());
    }

    private void translateName(String xid, String name) {
        if (japaneseNameCache.containsKey(xid) || geminiClient == null) return;
        translateNames(List.of(new ExternalMajorCandidateView("opentripmap", xid, name, "",
                "", 0d, 0d, null, "", 0d, null, List.of())));
    }

    private String nearestArea(double lat, double lon) {
        return OkinawaAreas.nearestArea(lat, lon, OkinawaAreas.allNames())
                .map(nearest -> nearest.area().name()).orElse("那覇市");
    }

    private PublicSpotInfo photo(String name, String area) {
        if (publicSpotInfoClient == null) return new PublicSpotInfo("", "", "", "");
        return publicSpotInfoClient.lookup(name, area).orElse(new PublicSpotInfo("", "", "", ""));
    }

    private static String category(String kinds) {
        String value = kinds == null ? "" : kinds.toLowerCase(Locale.ROOT);
        if (value.contains("museum") || value.contains("historic") || value.contains("architecture")
                || value.contains("cultural")) return "文化";
        if (value.contains("natural") || value.contains("beach") || value.contains("mountain")) return "自然";
        if (value.contains("restaurant") || value.contains("food") || value.contains("cafe")) return "グルメ";
        if (value.contains("sport") || value.contains("activity")) return "体験";
        return "情報なし";
    }

    private static String normalize(String value) {
        return value == null ? "" : value.replaceAll("[\\s・（）()、,.-]", "").toLowerCase(Locale.ROOT);
    }

    private static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        if (Double.isNaN(lat2) || Double.isNaN(lon2)) return Double.MAX_VALUE;
        return OkinawaAreas.distanceKm(lat1, lon1, lat2, lon2);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
