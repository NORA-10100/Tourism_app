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

        List<Spot> candidates = spotRepository.findByDeleteFlagOrderByCrowdScoreAscReviewScoreDesc(0)
                .stream()
                .filter(spot -> matches(spot.getArea(), request.area()))
                .filter(spot -> matches(spot.getCategory(), request.category()))
                .filter(spot -> matches(spot.getSpotType(), request.spotType()))
                .filter(spot -> !previouslySelected.contains(spot.getId()))
                .toList();
        List<SpotEvent> events = request.travelDate() == null ? List.of()
                : eventRepository.findByEventDateOrderByEventNameAsc(request.travelDate());
        return strategy.rank(candidates, events, request.travelDate(),
                request.preference(), request.language());
    }

    private static boolean matches(String value, String condition) {
        return condition == null || condition.isBlank() || Objects.equals(value, condition);
    }
}
