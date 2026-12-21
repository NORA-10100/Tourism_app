package com.example.kakeibo.spot;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;

/** Filters DB-owned spots and delegates ranking to a replaceable strategy. */
@Service
public class SpotRecommendationService {
    private final SpotRepository spotRepository;
    private final SpotEventRepository eventRepository;
    private final SpotSelectionHistoryRepository selectionHistoryRepository;
    private final SpotRecommendationStrategy strategy;

    public SpotRecommendationService(SpotRepository spotRepository,
            SpotEventRepository eventRepository,
            SpotSelectionHistoryRepository selectionHistoryRepository,
            SpotRecommendationStrategy strategy) {
        this.spotRepository = spotRepository;
        this.eventRepository = eventRepository;
        this.selectionHistoryRepository = selectionHistoryRepository;
        this.strategy = strategy;
    }

    public List<SpotRecommendationView> recommend(SpotRecommendationRequest request) {
        Set<Integer> previouslySelected = new HashSet<>();
        if (request.userId() != null) {
            selectionHistoryRepository.findAllByUserId(request.userId())
                    .forEach(history -> previouslySelected.add(history.getSpotId()));
        }

        Set<String> selectedAreas = new HashSet<>(request.areas());
        List<Spot> filteredCandidates = spotRepository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0)
                .stream()
                // メモ: 複数エリアはOR条件です。未指定（空）は従来どおり全エリア対象です。
                .filter(spot -> selectedAreas.isEmpty() || selectedAreas.contains(spot.getArea()))
                .filter(spot -> matches(spot.getCategory(), request.category()))
                .filter(spot -> matches(spot.getSpotType(), request.spotType()))
                .toList();
        List<Spot> candidates = filteredCandidates.stream()
                .filter(spot -> !previouslySelected.contains(spot.getId()))
                .toList();
        // Keep avoiding previously selected spots while alternatives exist. If filtering
        // removes every matching spot, return the matching set so the result is not empty.
        if (candidates.isEmpty() && !filteredCandidates.isEmpty()) {
            candidates = filteredCandidates;
        }
        List<SpotEvent> events = request.travelDate() == null ? List.of()
                : eventRepository.findByEventDateOrderByEventNameAsc(request.travelDate());
        return strategy.rank(request, candidates, events);
    }

    private static boolean matches(String value, String condition) {
        return condition == null || condition.isBlank() || Objects.equals(value, condition);
    }
}
