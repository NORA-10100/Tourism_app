package com.example.kakeibo.spot;

/**
 * OpenTripMap の詳細（places/xid/{xid}）で取得する値です。
 * extract は英語の説明文（wikipedia_extracts.text）で、画面にはそのまま出さず Gemini 側で日本語化します。
 */
public record OpenTripMapDetails(
        String xid,
        String name,
        Integer rate,
        String extract,
        String sourceUrl,
        Double latitude,
        Double longitude,
        String kinds,
        String officialSiteUrl) {

    public OpenTripMapDetails(String xid, String name, Integer rate, String extract, String sourceUrl) {
        this(xid, name, rate, extract, sourceUrl, null, null, null, null);
    }
}
