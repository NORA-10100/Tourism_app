package com.example.kakeibo.spot;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Gemini の提案理由生成設定です。モデル名は gemini.model で切り替えられ、既定は Flash-Lite 系です。
 * API キーは空を既定値とし、未設定でもアプリを起動できるようにします。
 */
@ConfigurationProperties(prefix = "gemini")
public record GeminiProperties(
        @DefaultValue("") String apiKey,
        @DefaultValue("gemini-3.5-flash-lite") String model,
        @DefaultValue("https://generativelanguage.googleapis.com/v1beta") String baseUrl,
        @DefaultValue("5") int maxSpots,
        @DefaultValue("60") int cacheTtlMinutes) {

    public boolean configured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public String effectiveModel() {
        return model == null || model.isBlank() ? "gemini-3.5-flash-lite" : model.trim();
    }
}
