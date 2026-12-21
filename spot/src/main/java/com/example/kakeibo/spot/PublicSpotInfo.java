package com.example.kakeibo.spot;

public record PublicSpotInfo(
        String sourceUrl,
        String sourceName,
        String text,
        String quote,
        String imageUrl,
        String imageSourceUrl,
        String license) {

    public PublicSpotInfo(String sourceUrl, String sourceName, String text, String quote) {
        this(sourceUrl, sourceName, text, quote, null, null, null);
    }
}
