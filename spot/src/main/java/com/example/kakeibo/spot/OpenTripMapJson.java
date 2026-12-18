package com.example.kakeibo.spot;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import tools.jackson.databind.JsonNode;

/**
 * OpenTripMap の公式ドキュメント形式の JSON を読み取ります。
 *
 * <p>半径検索は GeoJSON の FeatureCollection、詳細は places/xid/{xid} のオブジェクトです。</p>
 */
public final class OpenTripMapJson {

    private OpenTripMapJson() {
    }

    public static List<OpenTripMapCandidate> parseRadius(JsonNode root) {
        if (root == null) {
            return List.of();
        }
        JsonNode features = root.path("features");
        if (!features.isArray()) {
            return List.of();
        }
        List<OpenTripMapCandidate> candidates = new ArrayList<>();
        for (int i = 0; i < features.size(); i++) {
            JsonNode feature = features.get(i);
            if (feature == null || !feature.isObject()) {
                continue;
            }
            JsonNode properties = feature.path("properties");
            String xid = text(properties, "xid");
            if (xid.isBlank()) {
                continue;
            }
            // GeoJSON の coordinates は [経度, 緯度] の順です。
            JsonNode coordinates = feature.path("geometry").path("coordinates");
            Double longitude = numberAt(coordinates, 0);
            Double latitude = numberAt(coordinates, 1);
            candidates.add(new OpenTripMapCandidate(
                    xid,
                    text(properties, "name"),
                    integer(properties.get("rate")),
                    text(properties, "kinds"),
                    latitude,
                    longitude));
        }
        return List.copyOf(candidates);
    }

    public static Optional<OpenTripMapDetails> parseDetails(JsonNode root) {
        if (root == null || !root.isObject()) {
            return Optional.empty();
        }
        String xid = text(root, "xid");
        if (xid.isBlank()) {
            return Optional.empty();
        }
        JsonNode extracts = root.path("wikipedia_extracts");
        String extract = text(extracts, "text");
        String sourceUrl = firstUrl(
                text(root, "wikipedia"),
                text(root.path("sources"), "wikipedia"),
                text(root, "otm"),
                "https://opentripmap.com/en/card/" + xid);
        return Optional.of(new OpenTripMapDetails(
                xid,
                text(root, "name"),
                integer(root.get("rate")),
                extract,
                sourceUrl,
                decimal(root.path("point"), "lat"),
                decimal(root.path("point"), "lon"),
                text(root, "kinds"),
                firstUrl(text(root, "website"), text(root.path("source"), "website"))));
    }

    private static Double decimal(JsonNode node, String field) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isNumber()) {
            return null;
        }
        return value.doubleValue();
    }

    private static String text(JsonNode node, String field) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return "";
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isString()) {
            return "";
        }
        return value.asString().trim();
    }

    private static Integer integer(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        if (node.isNumber()) {
            return node.canConvertToInt() ? node.intValue() : (int) Math.round(node.doubleValue());
        }
        if (node.isString()) {
            try {
                return (int) Math.round(Double.parseDouble(node.asString().trim()));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static Double numberAt(JsonNode array, int index) {
        if (array == null || !array.isArray() || index >= array.size()) {
            return null;
        }
        JsonNode node = array.get(index);
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            return node.doubleValue();
        }
        if (node.isString()) {
            try {
                return Double.parseDouble(node.asString().trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static String firstUrl(String... values) {
        for (String value : values) {
            if (value != null && (value.startsWith("https://") || value.startsWith("http://"))) {
                return value;
            }
        }
        return null;
    }
}
