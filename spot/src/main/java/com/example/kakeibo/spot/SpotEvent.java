package com.example.kakeibo.spot;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "events")
public class SpotEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "event_date", nullable = false)
    private LocalDate eventDate;

    @Column(name = "event_name", nullable = false, length = 200)
    private String eventName;

    @Column(name = "spot_id")
    private Integer spotId;

    @Column(length = 50)
    private String area;

    protected SpotEvent() {
    }

    public SpotEvent(LocalDate eventDate, String eventName, Integer spotId, String area) {
        this.eventDate = eventDate;
        this.eventName = eventName;
        this.spotId = spotId;
        this.area = area;
    }

    public Integer getId() { return id; }
    public LocalDate getEventDate() { return eventDate; }
    public String getEventName() { return eventName; }
    public Integer getSpotId() { return spotId; }
    public String getArea() { return area; }
}
