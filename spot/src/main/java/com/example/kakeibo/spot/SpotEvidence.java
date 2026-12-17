package com.example.kakeibo.spot;

/**
 * 1スポット分の根拠付き提案理由です。
 *
 * <p>proposalReason は Gemini が生成した日本語の理由、sourceUrl は OpenTripMap 詳細で取得した
 * 参照元 URL、rate は OpenTripMap の人気度です。外部の根拠が無い場合は {@link #none()} を使います。</p>
 */
public record SpotEvidence(
        String proposalReason,
        String sourceUrl,
        String sourceLabel,
        Integer rate,
        String externalName) {

    public static SpotEvidence none() {
        return new SpotEvidence(null, null, null, null, null);
    }

    public boolean hasProposal() {
        return proposalReason != null && !proposalReason.isBlank();
    }

    public boolean hasSource() {
        return sourceUrl != null && !sourceUrl.isBlank();
    }

    public boolean hasAny() {
        return hasProposal() || hasSource() || rate != null;
    }
}
