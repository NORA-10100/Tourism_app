package com.example.kakeibo.spot;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/** Small, replaceable keyword matcher used until the Gemini strategy is supplied. */
@Component
public class MoodPreferenceMatcher {
    private static final List<String> KEYWORDS = List.of(
            "きれい", "綺麗", "景色", "絶景", "海", "海岸", "夕日", "夕焼け", "自然", "森", "滝",
            "静か", "穴場", "混雑", "歴史", "文化", "首里城", "祭り", "エイサー", "屋内", "雨",
            "家族", "子ども", "子供", "写真", "グルメ", "食べ", "体験", "動物", "水族館", "博物館",
            "美術館", "カフェ", "夜景", "ドライブ", "神社", "琉球", "伝統", "泳ぎ", "シュノーケリング",
            "市場", "買い物", "散歩", "温泉", "展望", "公園", "建築", "陶芸", "工芸");
    private static final Pattern ENGLISH_WORD = Pattern.compile("[a-z0-9]{2,}");

    public Match match(String preference, Spot spot) {
        if (preference == null || preference.isBlank()) return new Match(20, List.of(), List.of());
        String normalized = preference.toLowerCase(Locale.ROOT);
        Set<String> terms = new LinkedHashSet<>();
        for (String keyword : KEYWORDS) {
            if (normalized.contains(keyword.toLowerCase(Locale.ROOT))) terms.add(keyword);
        }
        Matcher english = ENGLISH_WORD.matcher(normalized);
        while (english.find()) terms.add(english.group());
        if (terms.isEmpty()) return new Match(20, List.of(), List.of());

        String searchable = searchableText(spot).toLowerCase(Locale.ROOT);
        List<String> matched = new ArrayList<>();
        for (String term : terms) {
            if (searchable.contains(term.toLowerCase(Locale.ROOT))) matched.add(term);
        }
        int score = (int) Math.round(40.0 * matched.size() / terms.size());
        return new Match(score, List.copyOf(terms), List.copyOf(matched));
    }

    private static String searchableText(Spot spot) {
        String text = spot.getName() + " " + spot.getCategory() + " " + spot.getArea();
        if ("local".equals(spot.getSpotType())) {
            // メモ: 表示・採点に使わない旧口コミ抜粋は検索対象にしません。
            text += " " + safe(spot.getDescription());
        }
        return text;
    }

    private static String safe(String value) { return value == null ? "" : value; }

    public record Match(int score, List<String> terms, List<String> matchedTerms) { }
}
