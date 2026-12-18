package com.example.kakeibo.spot;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * OpenTripMap API の設定です。API キーは空を既定値とし、未設定でもアプリを起動できるようにします。
 * キーは環境変数（OPENTRIPMAP_API_KEY）または Git 管理外の application-local.properties で指定します。
 */
@ConfigurationProperties(prefix = "opentripmap")
public record OpenTripMapProperties(
        @DefaultValue("") String apiKey,
        @DefaultValue("https://api.opentripmap.com/0.1/en") String baseUrl,
        @DefaultValue("500") int radiusMeters,
        @DefaultValue("1000") int fallbackRadiusMeters,
        @DefaultValue("10") int limit,
        @DefaultValue("60") int cacheTtlMinutes) {

    public boolean configured() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** API が対応する言語は en / ru のみで、日本語はありません。既定は en を使います。 */
    public String language() {
        return baseUrl != null && baseUrl.endsWith("/ru") ? "ru" : "en";
    }
}
