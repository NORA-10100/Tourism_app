package com.example.kakeibo.spot;

import java.util.List;
import java.util.Optional;

/**
 * OpenTripMap API の呼び出し口です。テストではモックに差し替えます。
 */
public interface OpenTripMapClient {

    List<OpenTripMapCandidate> searchRadius(double latitude, double longitude,
            int radiusMeters, int limit);

    Optional<OpenTripMapDetails> details(String xid);
}
