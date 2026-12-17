package com.example.kakeibo.spot;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * 既存のスコア方式（{@link ScoreBasedSpotRecommendationStrategy}）の結果を変えずに、
 * 上位スポットへ根拠付きの提案理由と参照元 URL を差し込むストラテジーです。
 *
 * <p>スコア計算・評価対象外の除外・換算方式は一切変更しません。根拠が取れない場合は
 * 元のタグ＋スコア理由をそのまま返します。</p>
 */
@Service
@Primary
public class EvidenceBasedSpotRecommendationStrategy implements SpotRecommendationStrategy {

    private static final Logger logger = LoggerFactory.getLogger(EvidenceBasedSpotRecommendationStrategy.class);

    private final ScoreBasedSpotRecommendationStrategy scoreBased;
    private final SpotEvidenceService evidenceService;
    private final GeminiProperties geminiProperties;

    public EvidenceBasedSpotRecommendationStrategy(ScoreBasedSpotRecommendationStrategy scoreBased,
            SpotEvidenceService evidenceService, GeminiProperties geminiProperties) {
        this.scoreBased = scoreBased;
        this.evidenceService = evidenceService;
        this.geminiProperties = geminiProperties;
    }

    @Override
    public List<SpotRecommendationView> rank(List<Spot> candidates, List<SpotEvent> events,
            LocalDate travelDate, String preference, String language) {
        return rank(new SpotRecommendationRequest(null, null, null, travelDate, preference, language, null),
                candidates, events);
    }

    @Override
    public List<SpotRecommendationView> rank(SpotRecommendationRequest request, List<Spot> candidates,
            List<SpotEvent> events) {
        List<Spot> safeCandidates = candidates == null ? List.of() : candidates;
        List<SpotEvent> safeEvents = events == null ? List.of() : events;
        SpotRecommendationRequest conditions = request == null
                ? new SpotRecommendationRequest(null, null, null, null, null, null, null)
                : request;

        List<SpotRecommendationView> base = scoreBased.rank(safeCandidates, safeEvents,
                conditions.travelDate(), conditions.preference(), conditions.language());
        if (base.isEmpty()) {
            return base;
        }
        try {
            int maxSpots = Math.max(1, geminiProperties.maxSpots());
            Map<Integer, Spot> byId = safeCandidates.stream()
                    .filter(spot -> spot != null && spot.getId() != null)
                    .collect(Collectors.toMap(Spot::getId, Function.identity(), (first, second) -> first));
            List<Spot> topSpots = base.stream()
                    .limit(maxSpots)
                    .map(view -> view.spot() == null ? null : byId.get(view.spot().id()))
                    .filter(Objects::nonNull)
                    .toList();
            if (topSpots.isEmpty()) {
                return base;
            }
            Map<Integer, SpotEvidence> evidence = evidenceService.evidenceFor(conditions, topSpots);
            if (evidence.isEmpty()) {
                return base;
            }
            return base.stream()
                    .map(view -> enrich(view,
                            view.spot() == null ? null : evidence.get(view.spot().id())))
                    .toList();
        } catch (Exception e) {
            logger.warn("Spot evidence enrichment failed; using score-based reasons", e);
            return base;
        }
    }

    private static SpotRecommendationView enrich(SpotRecommendationView view, SpotEvidence evidence) {
        if (evidence == null || !evidence.hasAny()) {
            return view;
        }
        List<String> reasons = new ArrayList<>(view.reasons() == null ? List.of() : view.reasons());
        if (evidence.rate() != null) {
            reasons.add("OpenTripMap人気度: " + evidence.rate());
        }
        return new SpotRecommendationView(view.spot(), view.score(), List.copyOf(reasons),
                view.eventMatch(), evidence);
    }
}
