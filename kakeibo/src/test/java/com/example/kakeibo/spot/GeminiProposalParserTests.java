package com.example.kakeibo.spot;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class GeminiProposalParserTests {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    @Test
    void readsTextFromGenerateContentResponseAndParsesReasons() throws Exception {
        JsonNode response;
        try (InputStream input = GeminiProposalParserTests.class
                .getResourceAsStream("/fixtures/gemini-response.json")) {
            assertThat(input).isNotNull();
            response = MAPPER.readTree(input);
        }

        Optional<String> text = GeminiProposalParser.textOf(response);
        assertThat(text).isPresent();
        Map<Integer, String> reasons = GeminiProposalParser.parseReasons(text.get());
        assertThat(reasons).containsEntry(1,
                "首里城公園は沖縄の歴史と文化を感じられる文化施設で、希望の「歴史」に合います。");
        assertThat(reasons).containsEntry(2, "根拠情報なし");
    }

    @Test
    void parsesCodeFencedJson() {
        Map<Integer, String> reasons = GeminiProposalParser.parseReasons("""
                ```json
                [{"spotId": 1, "reason": "海が見える場所です。"}]
                ```
                """);

        assertThat(reasons).containsEntry(1, "海が見える場所です。");
    }

    @Test
    void parsesObjectWithReasonsArray() {
        Map<Integer, String> reasons = GeminiProposalParser.parseReasons("""
                {"reasons":[{"spotId":"3","reason":"静かな公園です。"}]}
                """);

        assertThat(reasons).containsEntry(3, "静かな公園です。");
    }

    @Test
    void removesUrlsFromGeneratedReason() {
        Map<Integer, String> reasons = GeminiProposalParser.parseReasons(
                "[{\"spotId\":1,\"reason\":\"歴史的な場所です。詳細: https://example.org/x\"}]");

        assertThat(reasons.get(1)).isEqualTo("歴史的な場所です。詳細:");
        assertThat(reasons.get(1)).doesNotContain("http");
    }

    @Test
    void returnsEmptyForInvalidJson() {
        assertThat(GeminiProposalParser.parseReasons("not json")).isEmpty();
        assertThat(GeminiProposalParser.parseReasons("")).isEmpty();
    }
}
