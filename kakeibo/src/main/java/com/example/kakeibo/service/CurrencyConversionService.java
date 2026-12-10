package com.example.kakeibo.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

import org.springframework.stereotype.Service;

/** Shared sample exchange rates and yen conversion for all expense flows. */
@Service
public class CurrencyConversionService {

    private static final Map<String, BigDecimal> YEN_PER_UNIT = Map.of(
            "USD", new BigDecimal("149.32"),
            "EUR", new BigDecimal("160.28"),
            "KRW", new BigDecimal("0.11"),
            "TWD", new BigDecimal("4.62"));

    public Map<String, BigDecimal> rates() {
        return YEN_PER_UNIT;
    }

    public BigDecimal rateFor(String currency) {
        if (currency == null || currency.isBlank() || "JPY".equalsIgnoreCase(currency)) {
            return BigDecimal.ONE;
        }
        BigDecimal rate = YEN_PER_UNIT.get(currency.trim().toUpperCase());
        if (rate == null) {
            throw new IllegalArgumentException("対応していない通貨です。");
        }
        return rate;
    }

    public BigDecimal toYen(BigDecimal amount, String currency) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("金額は0以上で入力してください。");
        }
        return amount.multiply(rateFor(currency)).setScale(0, RoundingMode.HALF_UP);
    }
}
