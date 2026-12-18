-- 既存スポットへ公式サイトURLを任意追加します。既存行はNULLのままです。
ALTER TABLE spots ADD official_site_url VARCHAR2(2048);
