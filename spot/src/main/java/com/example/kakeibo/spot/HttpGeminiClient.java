package com.example.kakeibo.spot;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import tools.jackson.databind.JsonNode;

/**
 * Gemini generateContent API の HTTP クライアントです。
 *
 * <p>キー未設定時は外部へ接続しません。429（上限エラー）やその他の失敗時は empty を返し、
 * 呼び出し側で従来のタグ＋スコア理由表示へフォールバックします。ログに API キーは出しません。</p>
 */
@Service
public class HttpGeminiClient implements GeminiClient {

    private static final Logger logger = LoggerFactory.getLogger(HttpGeminiClient.class);

    private final GeminiProperties properties;
    private final RestClient restClient;

    @Autowired
    public HttpGeminiClient(GeminiProperties properties) {
        this(properties, createRestClient());
    }

    HttpGeminiClient(GeminiProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    @Override
    public Optional<String> generateJson(String prompt) {
        if (!properties.configured() || prompt == null || prompt.isBlank()) {
            return Optional.empty();
        }
        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                "generationConfig", Map.of(
                        "temperature", 0.2,
                        "responseMimeType", "application/json",
                        "maxOutputTokens", 2048));
        try {
            JsonNode response = restClient.post()
                    .uri(generateUri())
                    .header("x-goog-api-key", properties.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            return GeminiProposalParser.textOf(response);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            if (status == 429) {
                logger.warn("Gemini quota exhausted (429); falling back to score-based reasons");
            } else {
                logger.warn("Gemini request failed with status {}", status);
            }
            return Optional.empty();
        } catch (Exception e) {
            logger.warn("Gemini request failed: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    String generateUri() {
        String base = properties.baseUrl() == null ? "" : properties.baseUrl().replaceAll("/+$", "");
        return base + "/models/" + properties.effectiveModel() + ":generateContent";
    }

    private static RestClient createRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(20));
        return RestClient.builder().requestFactory(requestFactory).build();
    }
}
