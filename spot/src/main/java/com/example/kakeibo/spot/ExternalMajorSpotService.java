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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class ExternalMajorSpotService {

    private static final Logger logger = LoggerFactory.getLogger(ExternalMajorSpotService.class);

    private final OpenTripMapClient openTripMap;
    private final SpotRepository spotRepository;
    private final GeminiClient geminiClient;
    private final PublicSpotInfoClient publicSpotInfoClient;
    private final ConcurrentHashMap<String, String> japaneseNameCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, PublicSpotInfo> photoCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CandidateCacheEntry> candidateCache = new ConcurrentHashMap<>();

    public record CandidateCacheEntry(String xid, String name, Integer rate, String kinds,
            Double latitude, Double longitude, String area, String sourceUrl) {
    }

    public ExternalMajorSpotService(OpenTripMapClient openTripMap, SpotRepository spotRepository) {
        this(openTripMap, spotRepository, null, null);
    }

    public ExternalMajorSpotService(OpenTripMapClient openTripMap, SpotRepository spotRepository,
            GeminiClient geminiClient) {
        this(openTripMap, spotRepository, geminiClient, null);
    }

    @Autowired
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
                        List.of("スコア評価対象外（外部候補のため、公開条件への一致を確認できません）"));
                candidateCache.put(candidate.xid(), new CandidateCacheEntry(candidate.xid(),
                        candidate.name(), candidate.rate(), candidate.kinds(), candidate.latitude(),
                        candidate.longitude(), nearest.area().name(),
                        "https://opentripmap.com/en/card/" + candidate.xid()));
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
                            view.sourceUrl(), view.distanceKm(), view.score(), view.reasons(),
                            view.imageUrl(), view.imageSourceUrl(), view.imageLicense()));
                }
            }
        }
        result.removeIf(view -> hasNearbyDatabaseSpot(view));
        result.sort(Comparator.comparingInt((ExternalMajorCandidateView view) -> view.rate() == null ? 0 : view.rate()).reversed()
                .thenComparing(ExternalMajorCandidateView::name));
        int globalLimit = 20;
        if (result.size() > globalLimit) result = new ArrayList<>(result.subList(0, globalLimit));
        for (int i = 0; i < result.size(); i++) {
            ExternalMajorCandidateView view = result.get(i);
            CandidateCacheEntry cached = candidateCache.get(view.externalId());
            PublicSpotInfo photo = photo(view.name(), cached == null ? null : cached.name(), view.area());
            result.set(i, new ExternalMajorCandidateView(view.source(), view.externalId(), view.name(),
                    view.area(), view.category(), view.latitude(), view.longitude(), view.rate(),
                    view.sourceUrl(), view.distanceKm(), view.score(), view.reasons(),
                    photo.imageUrl(), photo.imageSourceUrl(), photo.license()));
        }
        return List.copyOf(result);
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
        String xid = externalId.trim();
        Optional<OpenTripMapDetails> details = openTripMap.details(xid);
        OpenTripMapDetails found;
        CandidateCacheEntry cached = candidateCache.get(xid);
        if (details.isPresent()) {
            found = details.get();
            if (cached != null && (found.name() == null || found.name().isBlank()
                    || found.latitude() == null || found.longitude() == null)) {
                found = new OpenTripMapDetails(
                        xid,
                        found.name() == null || found.name().isBlank() ? cached.name() : found.name(),
                        found.rate() == null ? cached.rate() : found.rate(),
                        found.extract(), found.sourceUrl() == null ? cached.sourceUrl() : found.sourceUrl(),
                        found.latitude() == null ? cached.latitude() : found.latitude(),
                        found.longitude() == null ? cached.longitude() : found.longitude(),
                        found.kinds() == null || found.kinds().isBlank() ? cached.kinds() : found.kinds(),
                        found.officialSiteUrl());
            }
        } else {
            if (cached == null) {
                logger.warn("OpenTripMap details unavailable and no cached candidate for xid {}", xid);
                return Optional.empty();
            }
            logger.warn("OpenTripMap details unavailable for xid {}; using cached search candidate", xid);
            found = new OpenTripMapDetails(cached.xid(), cached.name(), cached.rate(), null,
                    cached.sourceUrl(), cached.latitude(), cached.longitude(), cached.kinds(), null);
        }
        if (found.latitude() == null || found.longitude() == null || found.name() == null
                || found.name().isBlank()) {
            logger.warn("OpenTripMap candidate has insufficient location/name for xid {}", xid);
            return Optional.empty();
        }
        final OpenTripMapDetails resolved = found;
        PublicSpotInfo photo = photo(found.name(), cached == null ? null : cached.name(),
                nearestArea(found.latitude(), found.longitude()));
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
                    .filter(spot -> normalize(spot.getName()).equals(normalize(resolved.name()))
                            || distanceKm(spot.getLatitude().doubleValue(), spot.getLongitude().doubleValue(),
                                    resolved.latitude(), resolved.longitude()) <= 1.0)
                    .min(Comparator.comparingDouble(spot -> distanceKm(
                            spot.getLatitude().doubleValue(), spot.getLongitude().doubleValue(),
                            resolved.latitude(), resolved.longitude())));
        }
        Spot spot = existing.orElseGet(() -> new Spot(
                displayName, category(resolved.kinds()), nearestArea(resolved.latitude(), resolved.longitude()),
                BigDecimal.valueOf(resolved.latitude()), BigDecimal.valueOf(resolved.longitude()),
                null, null, null, null));
        spot.setSpotType("major");
        spot.setDescription(blankToNull(resolved.extract()));
        spot.setOfficialSiteUrl(blankToNull(resolved.officialSiteUrl()));
        spot.setSource("opentripmap");
        spot.setExternalId(externalId);
        spot.setSourceUrl(blankToNull(resolved.sourceUrl()));
        spot.setPopularityRate(resolved.rate());
        spot.setCategory(category(resolved.kinds()));
        spot.setImageUrl(photo.imageUrl());
        spot.setImageSourceUrl(photo.imageSourceUrl());
        spot.setImageLicense(photo.license());
        if (resolved.latitude() != null && resolved.longitude() != null) {
            spot.setLatitude(BigDecimal.valueOf(resolved.latitude()));
            spot.setLongitude(BigDecimal.valueOf(resolved.longitude()));
        }
        OkinawaAreas.nearestArea(resolved.latitude(), resolved.longitude(), OkinawaAreas.allNames())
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

    private PublicSpotInfo photo(String name, String alternateName, String area) {
        if (publicSpotInfoClient == null) return new PublicSpotInfo("", "", "", "");
        String cacheKey = (name == null ? "" : name.trim()) + "\n" + (area == null ? "" : area.trim());
        PublicSpotInfo cached = photoCache.get(cacheKey);
        if (cached != null) return cached;
        logger.debug("Looking up public photo information for candidate {}", cacheKey.replace('\n', ' '));
        PublicSpotInfo found = publicSpotInfoClient.lookup(name, area).orElse(null);
        if ((found == null || found.imageUrl() == null || found.imageUrl().isBlank())
                && alternateName != null && !alternateName.isBlank()
                && !alternateName.equalsIgnoreCase(name)) {
            PublicSpotInfo alternate = publicSpotInfoClient.lookup(alternateName, area).orElse(null);
            if (alternate != null && alternate.imageUrl() != null && !alternate.imageUrl().isBlank()) {
                found = alternate;
            }
        }
        if (found != null && found.imageUrl() != null && !found.imageUrl().isBlank()) {
            photoCache.put(cacheKey, found);
            return found;
        }
        if (found != null) return found;
        return new PublicSpotInfo("", "", "", "");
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
