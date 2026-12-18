package com.example.kakeibo.spot;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gemini の generateContent 応答からテキストを取り出し、提案理由の JSON を読み取ります。
 * 公式ドキュメントの candidates[].content.parts[].text 形式に対応します。
 */
public final class GeminiProposalParser {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final Pattern URL_PATTERN = Pattern.compile("(https?://|www\\.)\\S+");
    private static final String NO_EVIDENCE = "根拠情報なし";

    private GeminiProposalParser() {
    }

    /** generateContent の応答 JSON から、最初の候補のテキスト部分を連結して返します。 */
    public static Optional<String> textOf(JsonNode response) {
        if (response == null) {
            return Optional.empty();
        }
        JsonNode candidates = response.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            return Optional.empty();
        }
        JsonNode parts = candidates.get(0).path("content").path("parts");
        if (!parts.isArray()) {
            return Optional.empty();
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            JsonNode part = parts.get(i);
            JsonNode value = part.path("text");
            if (value.isString() && !value.asString().isBlank()) {
                if (!text.isEmpty()) {
                    text.append('\n');
                }
                text.append(value.asString());
            }
        }
        return text.isEmpty() ? Optional.empty() : Optional.of(text.toString());
    }

    /** モデルのテキストから spotId ごとの提案理由を読み取ります。 */
    public static Map<Integer, String> parseReasons(String text) {
        if (text == null || text.isBlank()) {
            return Map.of();
        }
        String json = extractJson(text);
        if (json.isEmpty()) {
            return Map.of();
        }
        try {
            JsonNode root = MAPPER.readTree(json);
            if (root == null) {
                return Map.of();
            }
            Map<Integer, String> result = new LinkedHashMap<>();
            collect(root, result);
            return Map.copyOf(result);
        } catch (Exception e) {
            return Map.of();
        }
    }

    private static void collect(JsonNode root, Map<Integer, String> result) {
        if (root.isArray()) {
            for (int i = 0; i < root.size(); i++) {
                parseItem(root.get(i)).forEach(result::putIfAbsent);
            }
            return;
        }
        if (!root.isObject()) {
            return;
        }
        JsonNode reasons = root.get("reasons");
        if (reasons != null && reasons.isArray()) {
            collect(reasons, result);
            return;
        }
        parseItem(root).forEach(result::putIfAbsent);
    }

    private static Map<Integer, String> parseItem(JsonNode node) {
        if (node == null || !node.isObject()) {
            return Map.of();
        }
        Integer spotId = integer(first(node, "spotId", "spot_id", "id"));
        String reason = text(first(node, "reason", "text"));
        if (spotId == null || reason.isBlank()) {
            return Map.of();
        }
        return Map.of(spotId, sanitize(reason));
    }

    private static JsonNode first(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode value = node.get(field);
            if (value != null && !value.isNull()) {
                return value;
            }
        }
        return null;
    }

    private static Integer integer(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            return node.canConvertToInt() ? node.intValue() : null;
        }
        if (node.isString()) {
            try {
                return Integer.valueOf(node.asString().trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull() || !node.isString()) {
            return "";
        }
        return node.asString().trim();
    }

    private static String sanitize(String reason) {
        String cleaned = URL_PATTERN.matcher(reason).replaceAll("");
        cleaned = cleaned.replaceAll("\\s+", " ").trim();
        if (cleaned.length() > 240) {
            cleaned = cleaned.substring(0, 240).trim();
        }
        return cleaned.isBlank() ? NO_EVIDENCE : cleaned;
    }

    private static String extractJson(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstLineEnd = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstLineEnd >= 0 && lastFence > firstLineEnd) {
                trimmed = trimmed.substring(firstLineEnd + 1, lastFence).trim();
            }
        }
        int objectStart = trimmed.indexOf('{');
        int arrayStart = trimmed.indexOf('[');
        if (arrayStart >= 0 && (objectStart < 0 || arrayStart < objectStart)) {
            int end = trimmed.lastIndexOf(']');
            if (end > arrayStart) {
                return trimmed.substring(arrayStart, end + 1);
            }
        }
        if (objectStart >= 0) {
            int end = trimmed.lastIndexOf('}');
            if (end > objectStart) {
                return trimmed.substring(objectStart, end + 1);
            }
        }
        return "";
    }
}
