package com.example.kakeibo.spot;

import java.util.Locale;
import java.time.LocalDateTime;

import org.springframework.context.MessageSource;

/**
 * 画面に表示するスポット1件分の値です。多言語の名前とカテゴリ名を解決済みにします。
 *
 * <p>口コミ評価・混雑度は根拠のある外部データではないため表示しません。DB の値は保持します。</p>
 */
public record SpotView(
        Integer id,
        String name,
        String categoryCode,
        String categoryLabel,
        String area,
        String businessHours,
        String accessInfo,
        double latitude,
        double longitude,
        String environmentType,
        String description,
        String officialSiteUrl,
        String source,
        String externalId,
        String sourceUrl,
        Integer popularityRate,
        String officialInfoSourceUrl,
        String officialInfoQuote,
        LocalDateTime officialInfoFetchedAt,
        String imageUrl,
        String imageSourceUrl,
        String imageLicense) {

    public static SpotView of(Spot spot, String language, MessageSource messages, Locale locale) {
        // メモ: Thymeleafへ渡す前に名称・カテゴリを表示言語へ解決します。
        String code = categoryCode(spot.getCategory());
        String categoryLabel = messages.getMessage(
                "spot.category." + code, null, spot.getCategory(), locale);

        return new SpotView(
                spot.getId(),
                LocalizedText.resolve(spot.getName(), language),
                code,
                categoryLabel,
                spot.getArea(),
                spot.getBusinessHours(),
                spot.getAccessInfo(),
                spot.getLatitude() == null ? 0 : spot.getLatitude().doubleValue(),
                spot.getLongitude() == null ? 0 : spot.getLongitude().doubleValue(),
                spot.getEnvironmentType(), spot.getDescription(), spot.getOfficialSiteUrl(),
                spot.getSource(), spot.getExternalId(), spot.getSourceUrl(),
                spot.getPopularityRate(), spot.getOfficialInfoSourceUrl(),
                spot.getOfficialInfoQuote(), spot.getOfficialInfoFetchedAt(),
                spot.getImageUrl(), spot.getImageSourceUrl(), spot.getImageLicense());
    }

    /** APIキー不要の通常の Google マップ検索 URL です。座標があれば座標で検索します。 */
    public String googleMapsUrl() {
        if (latitude != 0 || longitude != 0) {
            return "https://www.google.com/maps/search/?api=1&query=" + latitude + "," + longitude;
        }
        return "https://www.google.com/maps/search/?api=1&query="
                + java.net.URLEncoder.encode(name == null ? "" : name, java.nio.charset.StandardCharsets.UTF_8);
    }

    public static String categoryCode(String category) {
        // メモ: DBの日本語カテゴリを翻訳キーの末尾として使えるコードへ変換します。
        if (category == null) {
            return "other";
        }
        return switch (category) {
            case "自然" -> "nature";
            case "グルメ" -> "gourmet";
            case "文化" -> "culture";
            case "体験" -> "experience";
            default -> "other";
        };
    }
}
