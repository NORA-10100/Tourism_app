package com.example.kakeibo.spot;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;

/**
 * 上位スポットについて OpenTripMap の根拠情報を取得し、Gemini で提案理由をまとめて生成します。
 *
 * <p>スポットごとに Gemini を呼ばず、根拠が取れた上位スポット全件の理由を1回のリクエストで生成します。
 * 同じ条件・同じスポット集合の結果はキャッシュします。API キー未設定、API 失敗、根拠なしの場合は
 * 何も生成せず、呼び出し側で従来のタグ＋スコア理由表示にフォールバックします。</p>
 */
@Service
public class SpotEvidenceService {

    private static final int MAX_CACHE_ENTRIES = 200;
    private static final int MAX_DETAIL_ATTEMPTS = 3;

    private final OpenTripMapClient openTripMap;
    private final OpenTripMapSpotMatcher matcher;
    private final GeminiClient gemini;
    private final OpenTripMapProperties openTripMapProperties;
    private final GeminiProperties geminiProperties;
    private final SpotReasonPromptBuilder promptBuilder;
    private final ExpiringCache<EvidenceKey, Map<Integer, SpotEvidence>> cache;

    public SpotEvidenceService(OpenTripMapClient openTripMap,
            OpenTripMapSpotMatcher matcher,
            GeminiClient gemini,
            OpenTripMapProperties openTripMapProperties,
            GeminiProperties geminiProperties,
            SpotReasonPromptBuilder promptBuilder) {
        this.openTripMap = openTripMap;
        this.matcher = matcher;
        this.gemini = gemini;
        this.openTripMapProperties = openTripMapProperties;
        this.geminiProperties = geminiProperties;
        this.promptBuilder = promptBuilder;
        int ttlMinutes = Math.max(1, Math.min(
                Math.max(1, openTripMapProperties.cacheTtlMinutes()),
                Math.max(1, geminiProperties.cacheTtlMinutes())));
        this.cache = new ExpiringCache<>(Duration.ofMinutes(ttlMinutes), MAX_CACHE_ENTRIES);
    }

    public Map<Integer, SpotEvidence> evidenceFor(SpotRecommendationRequest request, List<Spot> topSpots) {
        if (topSpots == null || topSpots.isEmpty()) {
            return Map.of();
        }
        if (!openTripMapProperties.configured() && !geminiProperties.configured()) {
            return Map.of();
        }
        EvidenceKey key = EvidenceKey.of(request, topSpots);
        Map<Integer, SpotEvidence> cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        Map<Integer, SpotEvidence> loaded = loadEvidence(request, topSpots);
        if (cacheable(loaded)) {
            cache.put(key, loaded);
        }
        return loaded;
    }

    private Map<Integer, SpotEvidence> loadEvidence(SpotRecommendationRequest request, List<Spot> topSpots) {
        Map<Integer, SpotEvidence> evidence = new LinkedHashMap<>();
        List<SpotReasonPromptBuilder.SpotInput> promptItems = new ArrayList<>();
        boolean hasExternalEvidence = false;
        for (Spot spot : topSpots) {
            if (spot == null || spot.getId() == null) {
                continue;
            }
            Optional<OpenTripMapDetails> details = findDetails(spot);
            if (details.isPresent()) {
                OpenTripMapDetails found = details.get();
                if (found.extract() != null && !found.extract().isBlank()
                        && found.sourceUrl() != null && !found.sourceUrl().isBlank()) {
                    evidence.put(spot.getId(), new SpotEvidence(
                            null, found.sourceUrl(), "OpenTripMap", found.rate(), found.name()));
                    promptItems.add(SpotReasonPromptBuilder.SpotInput.of(spot, found));
                    hasExternalEvidence = true;
                    continue;
                }
            }
            // 名前が一致する OpenTripMap の候補が無いスポットも、上位全件を1回のプロンプトに含めます。
            // ただし生成文は使いません（参照元 URL を付けられず、別スポットの説明も根拠にしないため）。
            promptItems.add(SpotReasonPromptBuilder.SpotInput.of(spot, null));
        }
        if (!hasExternalEvidence) {
            return Map.of();
        }
        if (!geminiProperties.configured()) {
            return Map.copyOf(evidence);
        }

        String prompt = promptBuilder.build(request, promptItems);
        Optional<String> response = gemini.generateJson(prompt);
        if (response.isEmpty()) {
            return Map.copyOf(evidence);
        }
        Map<Integer, String> generated = GeminiProposalParser.parseReasons(response.get());
        if (generated.isEmpty()) {
            return Map.copyOf(evidence);
        }

        Map<Integer, SpotEvidence> enriched = new LinkedHashMap<>();
        for (Map.Entry<Integer, SpotEvidence> entry : evidence.entrySet()) {
            SpotEvidence base = entry.getValue();
            String reason = generated.get(entry.getKey());
            if (reason == null || reason.isBlank()) {
                enriched.put(entry.getKey(), base);
                continue;
            }
            enriched.put(entry.getKey(), new SpotEvidence(
                    reason, base.sourceUrl(), base.sourceLabel(), base.rate(), base.externalName()));
        }
        return Map.copyOf(enriched);
    }

    private Optional<OpenTripMapDetails> findDetails(Spot spot) {
        if (!openTripMapProperties.configured()
                || spot.getLatitude() == null || spot.getLongitude() == null) {
            return Optional.empty();
        }
        double latitude = spot.getLatitude().doubleValue();
        double longitude = spot.getLongitude().doubleValue();
        int radius = Math.max(1, openTripMapProperties.radiusMeters());
        int limit = Math.max(1, openTripMapProperties.limit());

        // 半径は小さめ（既定500m）から始め、名前が一致する候補が無いときだけ少し広げます。
        List<OpenTripMapSpotMatcher.Match> matches = matcher.rankedMatches(
                spot, openTripMap.searchRadius(latitude, longitude, radius, limit), radius);
        if (matches.isEmpty()) {
            int fallbackRadius = openTripMapProperties.fallbackRadiusMeters();
            if (fallbackRadius > radius) {
                matches = matcher.rankedMatches(spot,
                        openTripMap.searchRadius(latitude, longitude, fallbackRadius, limit),
                        fallbackRadius);
            }
        }
        // 近い同名候補が説明文を持たないことがあるため、一致度順に数件まで詳細を確認します。
        int attempts = 0;
        for (OpenTripMapSpotMatcher.Match match : matches) {
            if (attempts >= MAX_DETAIL_ATTEMPTS) {
                break;
            }
            attempts++;
            Optional<OpenTripMapDetails> details = detailWithExtract(spot, match.candidate());
            if (details.isPresent()) {
                return details;
            }
        }
        return Optional.empty();
    }

    private Optional<OpenTripMapDetails> detailWithExtract(Spot spot, OpenTripMapCandidate candidate) {
        Optional<OpenTripMapDetails> details = openTripMap.details(candidate.xid());
        if (details.isEmpty()) {
            return Optional.empty();
        }
        OpenTripMapDetails found = details.get();
        // 詳細側の名前も確認し、別スポットの説明を根拠にしないようにします。
        if (found.name() != null && !found.name().isBlank()
                && !matcher.namesMatch(spot, found.name())) {
            return Optional.empty();
        }
        if (found.extract() == null || found.extract().isBlank()) {
            return Optional.empty();
        }
        Integer rate = found.rate() != null ? found.rate() : candidate.rate();
        String name = found.name() == null || found.name().isBlank()
                ? candidate.name() : found.name();
        String sourceUrl = found.sourceUrl() == null || found.sourceUrl().isBlank()
                ? "https://opentripmap.com/en/card/" + candidate.xid()
                : found.sourceUrl();
        return Optional.of(new OpenTripMapDetails(
                found.xid() == null || found.xid().isBlank() ? candidate.xid() : found.xid(),
                name, rate, found.extract(), sourceUrl));
    }

    private boolean cacheable(Map<Integer, SpotEvidence> evidence) {
        if (evidence.isEmpty() || !geminiProperties.configured()) {
            return true;
        }
        // 429 などで Gemini が全件失敗した結果はキャッシュせず、次の検索で再試行できるようにします。
        return evidence.values().stream().anyMatch(SpotEvidence::hasProposal);
    }

    private record EvidenceKey(String area, String category, String spotType, LocalDate travelDate,
            String preference, String language, List<Integer> spotIds) {

        static EvidenceKey of(SpotRecommendationRequest request, List<Spot> spots) {
            SpotRecommendationRequest conditions = request == null
                    ? new SpotRecommendationRequest(null, null, null, null, null, null, null)
                    : request;
            List<Integer> ids = spots.stream()
                    .map(Spot::getId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .sorted()
                    .toList();
            return new EvidenceKey(
                    normalize(conditions.area()),
                    normalize(conditions.category()),
                    normalize(conditions.spotType()),
                    conditions.travelDate(),
                    normalize(conditions.preference()),
                    normalize(conditions.language()),
                    ids);
        }

        private static String normalize(String value) {
            return value == null ? "" : value.trim();
        }
    }
}
