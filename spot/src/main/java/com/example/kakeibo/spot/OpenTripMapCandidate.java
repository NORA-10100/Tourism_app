package com.example.kakeibo.spot;

/**
 * OpenTripMap の半径検索（places/radius）で返る候補1件です。
 * 半径検索は近くの観光地一覧を返すだけで、DB のスポットそのものとは限りません。
 */
public record OpenTripMapCandidate(
        String xid,
        String name,
        Integer rate,
        String kinds,
        Double latitude,
        Double longitude) {
}
