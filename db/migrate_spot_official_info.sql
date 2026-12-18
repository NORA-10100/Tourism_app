-- 公式サイト取得結果の出典・引用・取得日時を保存します。
ALTER TABLE spots ADD (
    official_info_source_url VARCHAR2(2048),
    official_info_quote VARCHAR2(4000),
    official_info_fetched_at TIMESTAMP
);
