package com.example.kakeibo.spot;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "spot_selection_history", uniqueConstraints = @UniqueConstraint(
        name = "uq_spot_selection_user_spot", columnNames = {"user_id", "spot_id"}))
public class SpotSelectionHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "user_id", nullable = false)
    private Integer userId;

    @Column(name = "spot_id", nullable = false)
    private Integer spotId;

    @Column(name = "selected_at", nullable = false, updatable = false)
    private LocalDateTime selectedAt;

    protected SpotSelectionHistory() {
    }

    public SpotSelectionHistory(Integer userId, Integer spotId) {
        this.userId = userId;
        this.spotId = spotId;
        this.selectedAt = LocalDateTime.now();
    }

    public Integer getId() { return id; }
    public Integer getUserId() { return userId; }
    public Integer getSpotId() { return spotId; }
    public LocalDateTime getSelectedAt() { return selectedAt; }
}
