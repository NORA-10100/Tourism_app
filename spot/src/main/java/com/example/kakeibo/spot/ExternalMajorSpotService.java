package com.example.kakeibo.spot;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

@Service
public class ExternalMajorSpotService {

    private final OpenTripMapClient openTripMap;
    private final SpotRepository spotRepository;

    public ExternalMajorSpotService(OpenTripMapClient openTripMap, SpotRepository spotRepository) {
        this.openTripMap = openTripMap;
        this.spotRepository = spotRepository;
    }

    public List<ExternalMajorCandidateView> search(List<String> selectedAreas) {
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
                ExternalMajorCandidateView view = new ExternalMajorCandidateView(
                        "opentripmap", candidate.xid(), candidate.name(), nearest.area().name(),
                        category(candidate.kinds()), candidate.latitude(), candidate.longitude(), candidate.rate(),
                        "https://opentripmap.com/en/card/" + candidate.xid(),
                        nearest.distanceKm());
                deduplicated.putIfAbsent(candidate.xid(), view);
            }
        }
        List<ExternalMajorCandidateView> result = new ArrayList<>(deduplicated.values());
        result.sort(Comparator.comparingInt((ExternalMajorCandidateView view) -> view.rate() == null ? 0 : view.rate()).reversed()
                .thenComparing(ExternalMajorCandidateView::name));
        int globalLimit = areas.size() >= 20 ? 80 : areas.size() >= 10 ? 60 : 40;
        return result.size() > globalLimit ? result.subList(0, globalLimit) : List.copyOf(result);
    }

    public Optional<Integer> detailToSpot(String source, String externalId) {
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
        Optional<Spot> existing = spotRepository.findBySourceAndExternalId("opentripmap", externalId);
        if (existing.isEmpty()) {
            List<Spot> nearby = spotRepository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0);
            existing = nearby.stream()
                    .filter(spot -> normalize(spot.getName()).equals(normalize(found.name()))
                            && spot.getLatitude() != null && spot.getLongitude() != null
                            && distanceKm(spot.getLatitude().doubleValue(), spot.getLongitude().doubleValue(),
                                    found.latitude(), found.longitude()) <= 1.0)
                    .min(Comparator.comparingDouble(spot -> distanceKm(
                            spot.getLatitude().doubleValue(), spot.getLongitude().doubleValue(),
                            found.latitude(), found.longitude())));
        }
        Spot spot = existing.orElseGet(() -> new Spot(
                found.name(), category(found.kinds()), nearestArea(found.latitude(), found.longitude()),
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
        if (found.latitude() != null && found.longitude() != null) {
            spot.setLatitude(BigDecimal.valueOf(found.latitude()));
            spot.setLongitude(BigDecimal.valueOf(found.longitude()));
        }
        OkinawaAreas.nearestArea(found.latitude(), found.longitude(), OkinawaAreas.allNames())
                .ifPresent(nearest -> spot.setArea(nearest.area().name()));
        return Optional.ofNullable(spotRepository.saveAndFlush(spot).getId());
    }

    private String nearestArea(double lat, double lon) {
        return OkinawaAreas.nearestArea(lat, lon, OkinawaAreas.allNames())
                .map(nearest -> nearest.area().name()).orElse("那覇市");
    }

    private static String category(String kinds) {
        String value = kinds == null ? "" : kinds.toLowerCase(Locale.ROOT);
        if (value.contains("museum") || value.contains("historic") || value.contains("architecture")
                || value.contains("cultural")) return "文化";
        if (value.contains("natural") || value.contains("beach") || value.contains("mountain")) return "自然";
        if (value.contains("restaurant") || value.contains("food") || value.contains("cafe")) return "グルメ";
        if (value.contains("sport") || value.contains("activity")) return "体験";
        return "文化";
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
