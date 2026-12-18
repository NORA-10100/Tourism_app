package com.example.kakeibo.spot;

import java.time.LocalDate;
import java.util.List;

/**
 * スポット検索の条件です。
 *
 * <p>areas は26市町村マスタから正規化した複数選択（OR条件）です。従来の単一 area 文字列を
 * 使う呼び出しも残し、有効な市町村名なら1件の選択として扱います。</p>
 */
public record SpotRecommendationRequest(
        String area,
        String category,
        String spotType,
        LocalDate travelDate,
        String preference,
        String language,
        Integer userId,
        List<String> selectedAreas) {

    public SpotRecommendationRequest {
        selectedAreas = OkinawaAreas.normalizeSelection(selectedAreas);
    }

    /** 従来の単一 area 指定との互換コンストラクタです。 */
    public SpotRecommendationRequest(String area, String category, String spotType,
            LocalDate travelDate, String preference, String language, Integer userId) {
        this(area, category, spotType, travelDate, preference, language, userId,
                legacySelection(area));
    }

    public List<String> areas() {
        return selectedAreas;
    }

    /** 画面・プロンプト・キャッシュキー用のエリア表示名です。 */
    public String areaLabel() {
        if (selectedAreas.isEmpty()) {
            return area == null ? "" : area.trim();
        }
        if (selectedAreas.size() == OkinawaAreas.all().size()) {
            return "すべてのエリア";
        }
        return String.join("・", selectedAreas);
    }

    private static List<String> legacySelection(String area) {
        if (area == null || area.isBlank()) {
            return List.of();
        }
        // 1つのパラメータにカンマ区切りで渡された場合も受け付けます。
        return OkinawaAreas.normalizeSelection(List.of(area.split("[,、]")));
    }
}
