package com.example.kakeibo.spot;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SpotEventRepository extends JpaRepository<SpotEvent, Integer> {
    List<SpotEvent> findByEventDateOrderByEventNameAsc(LocalDate eventDate);
}
