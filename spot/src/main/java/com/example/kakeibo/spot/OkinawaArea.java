package com.example.kakeibo.spot;

/**
 * 沖縄本島の市町村エリア1件分です。
 *
 * <p>中心座標と検索半径は、市町村役場（市役所・町村役場）のおおよその位置を中心に、
 * OpenTripMap の周辺検索でその市町村と周辺の候補を拾える範囲をメートルで表します。</p>
 */
public record OkinawaArea(
        String name,
        String groupCode,
        double centerLatitude,
        double centerLongitude,
        int radiusMeters) {

    public boolean containsRadius(int radius) {
        return radius >= 1;
    }
}
