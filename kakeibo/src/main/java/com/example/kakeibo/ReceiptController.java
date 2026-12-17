package com.example.kakeibo;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.example.currency.ExchangeRateService;
import com.example.currency.RateSnapshot;
import com.example.kakeibo.common.SessionUser;

import jakarta.servlet.http.HttpSession;

/**
 * レシート読み取り（OCR）と、読み取った支出の登録。
 * 基本設計書 2-1-1「レシート撮影（OCR）」／2-2-1「支出確認・編集画面」に対応。
 */
@Controller
public class ReceiptController {

    private final ReceiptOcrService ocrService;
    private final ExpenseRepository repository;
    private final ExchangeRateService exchangeRateService;

    public ReceiptController(ReceiptOcrService ocrService, ExpenseRepository repository,
            ExchangeRateService exchangeRateService) {
        this.ocrService = ocrService;
        this.repository = repository;
        this.exchangeRateService = exchangeRateService;
    }

    private static String userId(HttpSession session) {
        return (String) session.getAttribute("expenseUserId");
    }

    // レシート撮影・アップロード画面
    @GetMapping("/receipts/scan")
    public String scan(Model model, HttpSession session) {
        if (userId(session) == null) {
            return "redirect:/login";
        }
        model.addAttribute("categories", ExpenseController.CATEGORIES);
        Map<String, BigDecimal> rates = new java.util.LinkedHashMap<>();
        exchangeRateService.snapshot(SessionUser.language(session)).rates().stream()
                .filter(rate -> List.of("USD", "CNY", "KRW").contains(rate.code()))
                .forEach(rate -> rates.put(rate.code(), rate.rate()));
        model.addAttribute("rates", rates);
        return "receipts/scan";
    }

    // 画像を読み取って、金額などを JSON で返す（画面から fetch で呼ぶ）
    @PostMapping("/api/receipts/scan")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> scanApi(
            @RequestParam("file") MultipartFile file,
            HttpSession session) {

        if (userId(session) == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "ログインしてください。"));
        }

        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "レシート画像を選択してください。"));
        }

        String contentType = normalizeContentType(file.getContentType());
        if (!isSupportedImage(contentType)) {
            contentType = guessContentType(file.getOriginalFilename());
        }
        if (!isSupportedImage(contentType)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error",
                            "画像ファイル（JPEG / PNG）を選択してください。HEIC形式の場合はJPEGに変換してから送信してください。"));
        }

        try {
            ReceiptOcrService.ReceiptData data =
                    ocrService.read(file.getBytes(), contentType);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("itemName", data.itemName());
            body.put("amount", data.amount());
            body.put("date", data.date().toString());
            body.put("category", data.category());
            body.put("currency", data.currency());
            return ResponseEntity.ok(body);

        } catch (ReceiptOcrService.ReceiptOcrException e) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("error", e.getMessage());
            if (e.getDetail() != null && !e.getDetail().isBlank()) {
                body.put("detail", e.getDetail());
            }
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(body);

        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "画像ファイルを読み込めませんでした。"));
        }
    }

    // スマートフォンの写真は大きいことがあるため、上限超過時もJSONで理由を返します。
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> handleUploadTooLarge(
            MaxUploadSizeExceededException e) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(Map.of("error",
                        "画像サイズが大きすぎます。20MB以下の画像を選ぶか、撮り直してください。"));
    }

    // 保存時の入力形式エラーは、画面へ戻してメッセージを表示します。
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public String handleSaveArgumentTypeMismatch(MethodArgumentTypeMismatchException e,
            RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("error", "入力内容の形式を確認してください。");
        return "redirect:/receipts/scan";
    }

    private static String normalizeContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return null;
        }
        String normalized = contentType.toLowerCase(Locale.ROOT);
        int separator = normalized.indexOf(';');
        if (separator >= 0) {
            normalized = normalized.substring(0, separator);
        }
        return normalized.trim();
    }

    private static boolean isSupportedImage(String contentType) {
        if (contentType == null) {
            return false;
        }
        return "image/jpeg".equals(contentType)
                || "image/jpg".equals(contentType)
                || "image/pjpeg".equals(contentType)
                || "image/png".equals(contentType)
                || "image/x-png".equals(contentType);
    }

    private static String guessContentType(String filename) {
        if (filename == null) {
            return null;
        }
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        return null;
    }

    // 読み取り結果を確認して支出を登録する
    @PostMapping("/receipts/save")
    public String save(
            @RequestParam(required = false) String itemName,
            @RequestParam(required = false) BigDecimal amountJpy,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expenseDate,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String currency,
            @RequestParam(required = false) BigDecimal originalAmount,
            RedirectAttributes redirectAttributes,
            HttpSession session) {

        String userId = userId(session);
        if (userId == null) {
            return "redirect:/login";
        }

        String trimmedItemName = itemName == null ? "" : itemName.trim();
        String trimmedCategory = category == null ? "" : category.trim();

        if (trimmedItemName.isBlank()) {
            redirectAttributes.addFlashAttribute("error", "品目名を入力してください。");
            return "redirect:/receipts/scan";
        }
        if (trimmedItemName.length() > 50) {
            redirectAttributes.addFlashAttribute("error", "品目名は50文字以内で入力してください。");
            return "redirect:/receipts/scan";
        }
        String resolvedCurrency = currency == null || currency.isBlank()
                ? "JPY" : currency.trim().toUpperCase(Locale.ROOT);
        BigDecimal resolvedOriginalAmount = originalAmount;
        if (resolvedOriginalAmount == null && "JPY".equals(resolvedCurrency)) {
            resolvedOriginalAmount = amountJpy;
        }
        BigDecimal yenAmount;
        BigDecimal appliedRate;
        Map<String, BigDecimal> appliedRates = new LinkedHashMap<>();
        try {
            RateSnapshot snapshot = exchangeRateService.snapshot(SessionUser.language(session));
            snapshot.rates().stream().filter(rate -> List.of("USD", "CNY", "KRW").contains(rate.code()))
                    .forEach(rate -> appliedRates.put(rate.code(), rate.rate()));
            appliedRate = "JPY".equals(resolvedCurrency) ? BigDecimal.ONE
                    : appliedRates.get(resolvedCurrency);
            if (appliedRate == null) {
                throw new IllegalArgumentException("対応していない通貨です。");
            }
            if (resolvedOriginalAmount == null || resolvedOriginalAmount.signum() < 0) {
                throw new IllegalArgumentException("金額を確認してください。");
            }
            yenAmount = resolvedOriginalAmount.multiply(appliedRate)
                    .setScale(0, java.math.RoundingMode.HALF_UP);
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("error", "通貨または金額を確認してください。");
            return "redirect:/receipts/scan";
        }
        if (yenAmount.signum() <= 0) {
            redirectAttributes.addFlashAttribute("error", "金額は0より大きい数値を入力してください。");
            return "redirect:/receipts/scan";
        }
        if (yenAmount.scale() > 2 || yenAmount.precision() > 10) {
            redirectAttributes.addFlashAttribute("error", "金額の形式を確認してください。");
            return "redirect:/receipts/scan";
        }
        if (expenseDate == null) {
            redirectAttributes.addFlashAttribute("error", "支出日を入力してください。");
            return "redirect:/receipts/scan";
        }
        if (trimmedCategory.isBlank() || !ExpenseController.CATEGORIES.contains(trimmedCategory)) {
            redirectAttributes.addFlashAttribute("error", "カテゴリを選択してください。");
            return "redirect:/receipts/scan";
        }

        Expense expense = new Expense();
        expense.setUserId(userId);
        expense.setItemName(trimmedItemName);
        expense.setAmountJpy(yenAmount);
        expense.setExpenseDate(expenseDate);
        expense.setCategory(trimmedCategory);
        expense.setExchangeRateToJpy(appliedRate);
        expense.setUsdRateToJpy(appliedRates.get("USD"));
        expense.setCnyRateToJpy(appliedRates.get("CNY"));
        expense.setKrwRateToJpy(appliedRates.get("KRW"));

        // 外貨のレシートは元通貨・元金額も残す（円換算は為替機能側の担当）
        if (!"JPY".equals(resolvedCurrency)) {
            expense.setOriginalCurrency(resolvedCurrency);
            expense.setOriginalAmount(resolvedOriginalAmount);
        } else {
            expense.setOriginalCurrency("JPY");
        }

        repository.save(expense);

        redirectAttributes.addFlashAttribute("message", "レシートから支出を登録しました。");
        return "redirect:/expenses";
    }
}
