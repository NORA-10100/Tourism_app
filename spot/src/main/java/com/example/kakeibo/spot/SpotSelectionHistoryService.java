package com.example.kakeibo.spot;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SpotSelectionHistoryService {
    private final SpotSelectionHistoryRepository repository;

    public SpotSelectionHistoryService(SpotSelectionHistoryRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void recordSelection(Integer userId, Integer spotId) {
        if (userId != null && !repository.existsByUserIdAndSpotId(userId, spotId)) {
            repository.save(new SpotSelectionHistory(userId, spotId));
        }
    }
}
