package com.example.kakeibo.spot;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 半径検索で返った「近くの観光地一覧」から、DB のスポットと対応する候補だけを選びます。
 *
 * <p>名前が一致・類似しない候補は距離が近くても採用しません。別スポットの説明を
 * DB スポットの根拠にしてしまう誤対応を防ぐためです。</p>
 */
@Component
public class OpenTripMapSpotMatcher {

    private static final double MIN_SIMILARITY = 0.72;
    private static final double EARTH_RADIUS_METERS = 6_371_000.0;
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    public Optional<Match> match(Spot spot, List<OpenTripMapCandidate> candidates, int radiusMeters) {
        return rankedMatches(spot, candidates, radiusMeters).stream().findFirst();
    }

    /**
     * 一致度が高い順（同じなら近い順）に候補を返します。
     * 同名の候補が複数ある場合に、説明文を持つ候補まで順に確認するためです。
     */
    public List<Match> rankedMatches(Spot spot, List<OpenTripMapCandidate> candidates, int radiusMeters) {
        if (spot == null || candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        List<String> dbNames = databaseNames(spot);
        if (dbNames.isEmpty() || spot.getLatitude() == null || spot.getLongitude() == null) {
            return List.of();
        }
        double spotLat = spot.getLatitude().doubleValue();
        double spotLon = spot.getLongitude().doubleValue();

        List<Match> matches = new ArrayList<>();
        for (OpenTripMapCandidate candidate : candidates) {
            if (candidate == null || isBlank(candidate.xid()) || isBlank(candidate.name())
                    || candidate.latitude() == null || candidate.longitude() == null) {
                continue;
            }
            double distance = distanceMeters(spotLat, spotLon,
                    candidate.latitude(), candidate.longitude());
            if (distance > radiusMeters) {
                continue;
            }
            double similarity = maxSimilarity(candidate.name(), dbNames);
            if (similarity < MIN_SIMILARITY) {
                continue;
            }
            // 名前の一致度を優先し、同じくらいなら近い候補を選びます。
            double rank = similarity * 10_000.0 - distance;
            matches.add(new Match(candidate, distance, similarity, rank));
        }
        matches.sort(Comparator.comparingDouble(Match::rank).reversed());
        return List.copyOf(matches);
    }

    public boolean namesMatch(Spot spot, String candidateName) {
        if (spot == null || isBlank(candidateName)) {
            return false;
        }
        List<String> dbNames = databaseNames(spot);
        return !dbNames.isEmpty() && maxSimilarity(candidateName, dbNames) >= MIN_SIMILARITY;
    }

    private static List<String> databaseNames(Spot spot) {
        String raw = spot.getName();
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        String trimmed = raw.trim();
        if (!trimmed.startsWith("{")) {
            return List.of(trimmed);
        }
        try {
            JsonNode node = MAPPER.readTree(trimmed);
            if (node == null || !node.isObject()) {
                return List.of(trimmed);
            }
            List<String> names = new ArrayList<>();
            for (var entry : node.properties()) {
                JsonNode value = entry.getValue();
                if (value != null && value.isString() && !value.asString().isBlank()) {
                    names.add(value.asString().trim());
                }
            }
            return List.copyOf(names);
        } catch (Exception e) {
            return List.of(trimmed);
        }
    }

    private static double maxSimilarity(String candidateName, List<String> dbNames) {
        String candidate = normalize(candidateName);
        if (candidate.isEmpty()) {
            return 0;
        }
        double best = 0;
        for (String dbName : dbNames) {
            String db = normalize(dbName);
            if (db.isEmpty()) {
                continue;
            }
            best = Math.max(best, similarity(candidate, db, candidateName, dbName));
        }
        return best;
    }

    private static double similarity(String candidate, String db, String rawCandidate, String rawDb) {
        if (candidate.equals(db)) {
            return 1.0;
        }
        if (candidate.length() >= 4 && db.length() >= 4
                && (candidate.contains(db) || db.contains(candidate))) {
            return 0.9;
        }
        double token = tokenSimilarity(rawCandidate, rawDb);
        if (token >= 0.5) {
            return Math.max(0.8, token * 0.95);
        }
        return levenshteinRatio(candidate, db);
    }

    private static double tokenSimilarity(String a, String b) {
        Set<String> first = tokens(a);
        Set<String> second = tokens(b);
        if (first.isEmpty() || second.isEmpty()) {
            return 0;
        }
        int shared = 0;
        for (String token : first) {
            if (second.contains(token)) {
                shared++;
            }
        }
        return (double) shared / Math.max(first.size(), second.size());
    }

    private static Set<String> tokens(String value) {
        Set<String> result = new LinkedHashSet<>();
        String normalized = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
        for (String token : normalized.split("[^\\p{L}\\p{N}]+")) {
            if (!token.isBlank()) {
                result.add(token);
            }
        }
        return result;
    }

    private static String normalize(String value) {
        String normalized = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < normalized.length(); i++) {
            char ch = normalized.charAt(i);
            if (Character.isLetterOrDigit(ch)) {
                builder.append(ch);
            }
        }
        return builder.toString();
    }

    private static double levenshteinRatio(String a, String b) {
        String left = a.length() > 80 ? a.substring(0, 80) : a;
        String right = b.length() > 80 ? b.substring(0, 80) : b;
        int max = Math.max(left.length(), right.length());
        if (max == 0) {
            return 1.0;
        }
        int distance = levenshtein(left, right);
        return 1.0 - ((double) distance / max);
    }

    private static int levenshtein(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }

    static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                        * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public record Match(OpenTripMapCandidate candidate, double distanceMeters,
            double similarity, double rank) {
    }
}
