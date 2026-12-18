package com.example.kakeibo.spot;

import java.util.Optional;

/**
 * Gemini API の呼び出し口です。テストではモックに差し替えます。
 * 上位スポット全件分の提案理由をまとめて1回のリクエストで生成するために使います。
 */
public interface GeminiClient {

    /** プロンプトを送り、モデルが返したテキストを返します。失敗・キー未設定時は empty です。 */
    Optional<String> generateJson(String prompt);
}
