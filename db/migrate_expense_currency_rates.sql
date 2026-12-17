-- 支出ごとの登録時為替レートを保存し、合計の外貨表示を後日も固定する。
-- 既存行の他通貨レートは登録当時の履歴がないため、実行時点の exchange_rates
-- （未登録の場合は参考レート）で一度だけ補完して固定する。

ALTER TABLE expenses ADD (
    usd_rate_to_jpy NUMBER(12,6) DEFAULT 149.32,
    cny_rate_to_jpy NUMBER(12,6) DEFAULT 20.55,
    krw_rate_to_jpy NUMBER(12,6) DEFAULT 0.11
);

UPDATE expenses e
SET usd_rate_to_jpy = CASE
        WHEN UPPER(e.original_currency) = 'USD' AND e.exchange_rate_to_jpy IS NOT NULL
            THEN e.exchange_rate_to_jpy
        ELSE NVL((SELECT r.rate_to_jpy FROM exchange_rates r WHERE r.currency_code = 'USD'), 149.32)
    END,
    cny_rate_to_jpy = CASE
        WHEN UPPER(e.original_currency) = 'CNY' AND e.exchange_rate_to_jpy IS NOT NULL
            THEN e.exchange_rate_to_jpy
        ELSE NVL((SELECT r.rate_to_jpy FROM exchange_rates r WHERE r.currency_code = 'CNY'), 20.55)
    END,
    krw_rate_to_jpy = CASE
        WHEN UPPER(e.original_currency) = 'KRW' AND e.exchange_rate_to_jpy IS NOT NULL
            THEN e.exchange_rate_to_jpy
        ELSE NVL((SELECT r.rate_to_jpy FROM exchange_rates r WHERE r.currency_code = 'KRW'), 0.11)
    END;

COMMIT;
