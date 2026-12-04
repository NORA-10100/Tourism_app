package com.example.kakeibo.controller;

import java.math.BigDecimal;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.kakeibo.service.CurrencyConversionService;

import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/currency")
// メモ: 為替レートの表示と簡単な円換算画面を受け持ちます。
public class CurrencyController {

    private final CurrencyConversionService conversionService;

    public CurrencyController(CurrencyConversionService conversionService) {
        this.conversionService = conversionService;
    }

    // メモ: ログイン中だけ為替画面を表示します。
    @GetMapping
    public String currency(HttpSession session, Model model) {
        if (!Boolean.TRUE.equals(session.getAttribute("loggedIn"))) {
            return "redirect:/login";
        }
        model.addAttribute("rates", conversionService.rates());
        return "currency";
    }

    // メモ: 入力金額に選択したレートを掛けて、日本円に換算します。
    @PostMapping("/convert")
    public String convert(@RequestParam BigDecimal amount,
                          @RequestParam String currency,
                          HttpSession session,
                          Model model) {
        if (!Boolean.TRUE.equals(session.getAttribute("loggedIn"))) {
            return "redirect:/login";
        }

        model.addAttribute("rates", conversionService.rates());
        BigDecimal yenAmount;
        try {
            yenAmount = conversionService.toYen(amount, currency);
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", "金額と通貨を確認してください。");
            return "currency";
        }
        model.addAttribute("convertedAmount", yenAmount);
        model.addAttribute("inputAmount", amount);
        model.addAttribute("selectedCurrency", currency);
        return "currency";
    }
}
