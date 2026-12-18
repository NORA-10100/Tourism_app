-- 既存スポットへ外部取得元の識別・参照情報を追加します。
ALTER TABLE spots ADD (
    source VARCHAR2(30),
    external_id VARCHAR2(100),
    source_url VARCHAR2(2048),
    popularity_rate NUMBER
);

ALTER TABLE spots
    ADD CONSTRAINT uk_spots_source_external_id UNIQUE (source, external_id);
