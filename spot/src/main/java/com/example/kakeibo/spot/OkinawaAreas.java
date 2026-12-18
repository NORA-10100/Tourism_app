package com.example.kakeibo.spot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 沖縄本島の26市町村エリアの中央マスタです。
 *
 * <p>画面のチェックボックス、検索のOR条件、OpenTripMap の周辺検索の中心・半径は
 * すべてこの定義を使います。離島は含めません。</p>
 */
public final class OkinawaAreas {

    public static final String GROUP_NORTH = "north";
    public static final String GROUP_CENTRAL = "central";
    public static final String GROUP_SOUTH = "south";

    public record Group(String code, String messageKey, List<OkinawaArea> areas) {
    }

    private static final List<OkinawaArea> NORTH = List.of(
            area("名護市", GROUP_NORTH, 26.5917, 127.9772, 13000),
            area("国頭村", GROUP_NORTH, 26.7455, 128.1783, 18000),
            area("大宜味村", GROUP_NORTH, 26.7013, 128.1202, 9000),
            area("東村", GROUP_NORTH, 26.6333, 128.1567, 11000),
            area("今帰仁村", GROUP_NORTH, 26.6822, 127.9728, 7000),
            area("本部町", GROUP_NORTH, 26.6586, 127.8981, 8000),
            area("恩納村", GROUP_NORTH, 26.4975, 127.8535, 9000),
            area("宜野座村", GROUP_NORTH, 26.4824, 127.9722, 6000),
            area("金武町", GROUP_NORTH, 26.4562, 127.9260, 6000));

    private static final List<OkinawaArea> CENTRAL = List.of(
            area("沖縄市", GROUP_CENTRAL, 26.3342, 127.8057, 8000),
            area("うるま市", GROUP_CENTRAL, 26.3792, 127.8575, 12000),
            area("宜野湾市", GROUP_CENTRAL, 26.2815, 127.7780, 6000),
            area("読谷村", GROUP_CENTRAL, 26.3965, 127.7450, 7000),
            area("嘉手納町", GROUP_CENTRAL, 26.3617, 127.7630, 5000),
            area("北谷町", GROUP_CENTRAL, 26.3200, 127.7630, 5000),
            area("北中城村", GROUP_CENTRAL, 26.3010, 127.7930, 4000),
            area("中城村", GROUP_CENTRAL, 26.2672, 127.7912, 5000),
            area("西原町", GROUP_CENTRAL, 26.2490, 127.7650, 5000));

    private static final List<OkinawaArea> SOUTH = List.of(
            area("那覇市", GROUP_SOUTH, 26.2124, 127.6809, 7000),
            area("浦添市", GROUP_SOUTH, 26.2458, 127.7218, 5000),
            area("糸満市", GROUP_SOUTH, 26.1234, 127.6650, 8000),
            area("豊見城市", GROUP_SOUTH, 26.1772, 127.6689, 5000),
            area("南城市", GROUP_SOUTH, 26.1632, 127.7720, 10000),
            area("与那原町", GROUP_SOUTH, 26.1994, 127.7548, 3500),
            area("南風原町", GROUP_SOUTH, 26.1914, 127.7285, 4000),
            area("八重瀬町", GROUP_SOUTH, 26.1222, 127.7430, 6000));

    public static final List<Group> GROUPS = List.of(
            new Group(GROUP_NORTH, "spot.area.group.north", NORTH),
            new Group(GROUP_CENTRAL, "spot.area.group.central", CENTRAL),
            new Group(GROUP_SOUTH, "spot.area.group.south", SOUTH));

    private static final List<OkinawaArea> ALL = List.copyOf(GROUPS.stream()
            .flatMap(group -> group.areas().stream())
            .toList());

    private OkinawaAreas() {
    }

    public static List<OkinawaArea> all() {
        return ALL;
    }

    public static List<String> allNames() {
        return ALL.stream().map(OkinawaArea::name).toList();
    }

    public static Optional<OkinawaArea> find(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        String trimmed = name.trim();
        return ALL.stream().filter(area -> area.name().equals(trimmed)).findFirst();
    }

    public static boolean isValid(String name) {
        return find(name).isPresent();
    }

    /**
     * 指定した市町村の一覧を、重複と無効値を除いて中央マスタの順に返します。
     * 空や null は無視します。
     */
    public static List<String> normalizeSelection(Iterable<String> requested) {
        if (requested == null) {
            return List.of();
        }
        java.util.Set<String> names = new java.util.LinkedHashSet<>();
        for (String value : requested) {
            if (value == null) {
                continue;
            }
            find(value).ifPresent(area -> names.add(area.name()));
        }
        List<String> ordered = new ArrayList<>();
        for (String name : allNames()) {
            if (names.contains(name)) {
                ordered.add(name);
            }
        }
        return List.copyOf(ordered);
    }

    /** 2地点間のおおよその距離（km）。候補の市町村判定と表示に使います。 */
    public static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double earthRadiusKm = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return earthRadiusKm * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /** 選択した中心のうち最も近い市町村と距離を返します。 */
    public static Optional<NearestArea> nearestArea(double latitude, double longitude,
            List<String> selectedNames) {
        List<OkinawaArea> targets = selectedNames == null || selectedNames.isEmpty()
                ? ALL
                : selectedNames.stream().map(OkinawaAreas::find).flatMap(Optional::stream).toList();
        return targets.stream()
                .map(area -> new NearestArea(area,
                        distanceKm(latitude, longitude, area.centerLatitude(), area.centerLongitude())))
                .min(Comparator.comparingDouble(NearestArea::distanceKm));
    }

    public record NearestArea(OkinawaArea area, double distanceKm) {
    }

    private static OkinawaArea area(String name, String groupCode, double latitude, double longitude,
            int radiusMeters) {
        return new OkinawaArea(name, groupCode, latitude, longitude, radiusMeters);
    }
}
