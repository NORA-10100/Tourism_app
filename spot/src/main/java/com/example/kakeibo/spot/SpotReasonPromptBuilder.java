package com.example.kakeibo.spot;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Component;

/**
 * Gemini に送るプロンプトを作ります。送るのは検索条件とスポットの公開情報だけで、
 * ユーザー ID やメールアドレスなどの個人情報は含めません。
 */
@Component
public class SpotReasonPromptBuilder {

    private static final int MAX_EXTRACT_LENGTH = 1_200;

    public String build(SpotRecommendationRequest request, List<SpotInput> spots) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("あなたは沖縄の観光スポット提案アシスタントです。\n")
                .append("次の「ユーザー条件」と「スポット情報」だけを根拠に、各スポットが条件に合う理由を")
                .append("日本語で1〜2文（120文字以内）で書いてください。\n")
                .append("守るルール:\n")
                .append("- 入力に書かれていない事実・伝聞・推測を追加しない。\n")
                .append("- 英語の説明文は日本語に要約し、英語をそのまま出力しない。\n")
                .append("- OpenTripMapの説明が無いスポット、または根拠が足りないスポットは reason を「根拠情報なし」にする。\n")
                .append("- URLや出典表記は書かない（アプリ側で付与する）。\n")
                .append("- 個人情報（氏名・メール・ユーザーIDなど）は扱わない。\n")
                .append("- 出力はJSON配列のみ。コードフェンスや説明文を付けない。\n")
                .append("出力形式: [{\"spotId\": 1, \"reason\": \"...\"}]\n\n");

        prompt.append("ユーザー条件:\n");
        SpotRecommendationRequest conditions = request == null
                ? new SpotRecommendationRequest(null, null, null, null, null, null, null)
                : request;
        appendCondition(prompt, "エリア", conditions.area());
        appendCondition(prompt, "カテゴリ", conditions.category());
        appendCondition(prompt, "スポット種別", conditions.spotType());
        appendCondition(prompt, "希望・気分", conditions.preference());
        appendCondition(prompt, "旅行日", conditions.travelDate() == null
                ? "" : conditions.travelDate().toString());
        prompt.append('\n');

        prompt.append("スポット情報:\n");
        for (SpotInput spot : spots) {
            prompt.append(spot.spotId()).append(") spotId: ").append(spot.spotId()).append('\n');
            String name = safe(spot.nameJa()).isBlank() ? safe(spot.nameEn()) : spot.nameJa();
            String nameEn = safe(spot.nameEn());
            if (!safe(name).isBlank() && !nameEn.isBlank() && !nameEn.equals(name)) {
                prompt.append("   名前: ").append(name).append(" (English: ").append(nameEn).append(")\n");
            } else {
                prompt.append("   名前: ").append(safe(name)).append('\n');
            }
            prompt.append("   カテゴリ: ").append(safe(spot.category())).append('\n');
            prompt.append("   エリア: ").append(safe(spot.area())).append('\n');
            prompt.append("   屋内/屋外: ").append(environmentLabel(spot.environmentType())).append('\n');
            prompt.append("   評価: ").append(spot.reviewScore() == null
                    ? "未登録" : spot.reviewScore().toPlainString()).append('\n');
            prompt.append("   混雑度: ").append(spot.crowdScore() == null
                    ? "未登録" : spot.crowdScore()).append('\n');
            prompt.append("   OpenTripMapの説明（英語）: ")
                    .append(truncate(safe(spot.externalExtract()))).append('\n');
            prompt.append("   人気度（rate）: ").append(spot.rate() == null
                    ? "未取得" : spot.rate()).append('\n');
            prompt.append("   参照URL: ").append(safe(spot.sourceUrl())).append('\n');
            prompt.append('\n');
        }
        return prompt.toString();
    }

    private static void appendCondition(StringBuilder prompt, String label, String value) {
        prompt.append("- ").append(label).append(": ")
                .append(safe(value).isBlank() ? "指定なし" : value.trim()).append('\n');
    }

    private static String environmentLabel(String environmentType) {
        if ("indoor".equals(environmentType)) {
            return "屋内";
        }
        if ("outdoor".equals(environmentType)) {
            return "屋外";
        }
        return safe(environmentType).isBlank() ? "未登録" : environmentType;
    }

    private static String truncate(String value) {
        if (value.isBlank()) {
            return "なし";
        }
        String singleLine = value.replaceAll("\\s+", " ").trim();
        if (singleLine.length() <= MAX_EXTRACT_LENGTH) {
            return singleLine;
        }
        return singleLine.substring(0, MAX_EXTRACT_LENGTH) + "…";
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }

    /** プロンプトへ渡すスポットの公開情報です。 */
    public record SpotInput(
            Integer spotId,
            String nameJa,
            String nameEn,
            String category,
            String area,
            String environmentType,
            BigDecimal reviewScore,
            Integer crowdScore,
            String externalName,
            String externalExtract,
            String sourceUrl,
            Integer rate) {

        public static SpotInput of(Spot spot, OpenTripMapDetails details) {
            return new SpotInput(
                    spot.getId(),
                    LocalizedText.resolve(spot.getName(), "ja"),
                    LocalizedText.resolve(spot.getName(), "en"),
                    spot.getCategory(),
                    spot.getArea(),
                    spot.getEnvironmentType(),
                    spot.getReviewScore(),
                    spot.getCrowdScore(),
                    details == null ? null : details.name(),
                    details == null ? null : details.extract(),
                    details == null ? null : details.sourceUrl(),
                    details == null ? null : details.rate());
        }
    }
}
