package com.example.kakeibo.spot;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SpotSelectionHistoryRepository extends JpaRepository<SpotSelectionHistory, Integer> {
    boolean existsByUserIdAndSpotId(Integer userId, Integer spotId);
    List<SpotSelectionHistory> findAllByUserId(Integer userId);
}
