package com.example.kakeibo.spot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class OkinawaAreasTests {

    @Test
    void hasExactlyTheRequired26AreasInRegionalOrder() {
        assertThat(OkinawaAreas.all()).hasSize(26);
        assertThat(OkinawaAreas.GROUPS).hasSize(3);
        assertThat(OkinawaAreas.GROUPS.get(0).areas()).hasSize(9);
        assertThat(OkinawaAreas.GROUPS.get(1).areas()).hasSize(9);
        assertThat(OkinawaAreas.GROUPS.get(2).areas()).hasSize(8);
        assertThat(OkinawaAreas.allNames()).containsExactly(
                "名護市", "国頭村", "大宜味村", "東村", "今帰仁村", "本部町", "恩納村", "宜野座村", "金武町",
                "沖縄市", "うるま市", "宜野湾市", "読谷村", "嘉手納町", "北谷町", "北中城村", "中城村", "西原町",
                "那覇市", "浦添市", "糸満市", "豊見城市", "南城市", "与那原町", "南風原町", "八重瀬町");
        assertThat(OkinawaAreas.all().stream().map(OkinawaArea::radiusMeters).allMatch(radius -> radius > 0)).isTrue();
    }

    @Test
    void normalizesMultipleAreasAndIgnoresInvalidValues() {
        assertThat(OkinawaAreas.normalizeSelection(List.of("読谷村", "invalid", "那覇市", "読谷村")))
                .containsExactly("読谷村", "那覇市");
    }
}
