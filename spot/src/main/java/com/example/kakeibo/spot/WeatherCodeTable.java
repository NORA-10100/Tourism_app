package com.example.kakeibo.spot;

import java.util.Map;

/** Replace this locale-neutral lookup table when adding another display language. */
final class WeatherCodeTable {
    private static final Map<Integer, Condition> JAPANESE = Map.ofEntries(
            Map.entry(0, new Condition("☀️", "快晴")),
            Map.entry(1, new Condition("🌤️", "おおむね晴れ")),
            Map.entry(2, new Condition("⛅", "一部曇り")),
            Map.entry(3, new Condition("☁️", "曇り")),
            Map.entry(45, new Condition("🌫️", "霧")),
            Map.entry(48, new Condition("🌫️", "着氷性の霧")),
            Map.entry(51, new Condition("🌦️", "弱い霧雨")),
            Map.entry(53, new Condition("🌧️", "霧雨")),
            Map.entry(55, new Condition("🌧️", "強い霧雨")),
            Map.entry(56, new Condition("🌧️", "弱い着氷性の霧雨")),
            Map.entry(57, new Condition("🌧️", "強い着氷性の霧雨")),
            Map.entry(61, new Condition("🌦️", "弱い雨")),
            Map.entry(63, new Condition("🌧️", "雨")),
            Map.entry(65, new Condition("🌧️", "強い雨")),
            Map.entry(66, new Condition("🌧️", "弱い着氷性の雨")),
            Map.entry(67, new Condition("🌧️", "強い着氷性の雨")),
            Map.entry(71, new Condition("🌨️", "弱い雪")),
            Map.entry(73, new Condition("❄️", "雪")),
            Map.entry(75, new Condition("❄️", "強い雪")),
            Map.entry(77, new Condition("🌨️", "雪あられ")),
            Map.entry(80, new Condition("🌦️", "弱いにわか雨")),
            Map.entry(81, new Condition("🌧️", "にわか雨")),
            Map.entry(82, new Condition("🌧️", "強いにわか雨")),
            Map.entry(85, new Condition("🌨️", "弱いにわか雪")),
            Map.entry(86, new Condition("❄️", "強いにわか雪")),
            Map.entry(95, new Condition("⛈️", "雷雨")),
            Map.entry(96, new Condition("⛈️", "ひょうを伴う雷雨")),
            Map.entry(99, new Condition("⛈️", "強いひょうを伴う雷雨")));

    private WeatherCodeTable() {
    }

    static Condition japanese(int code) {
        return JAPANESE.getOrDefault(code, new Condition("❔", "不明"));
    }

    record Condition(String icon, String name) {
    }
}
