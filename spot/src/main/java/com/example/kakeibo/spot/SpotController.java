package com.example.kakeibo.spot;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.time.LocalDate;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.server.ResponseStatusException;

import com.example.kakeibo.common.SessionUser;

import jakarta.servlet.http.HttpSession;

/**
 * ローカルスポット提案の画面（条件入力・一覧/地図・詳細・日数選択・旅行プラン）を
 * 受け持ちます。画面ID 1-1-1 〜 1-5-1 に対応します。
 */
@Controller
@RequestMapping("/spots")
public class SpotController {

    private static final Logger logger = LoggerFactory.getLogger(SpotController.class);
    private static final String SELECTION_KEY = "selectedSpotIds";
    private static final String AREA_SESSION_KEY = "spotSelectedAreas";
    private static final String AREA_SUBMITTED_KEY = "areaSubmitted";
    private static final int MAX_DAYS = 4;

    private final SpotService spotService;
    private final SpotRecommendationService recommendationService;
    private final TravelPlanService travelPlanService;
    private final MessageSource messages;
    private final OpenMeteoWeatherService weatherService;
    private final SpotSelectionHistoryService selectionHistoryService;
    private final ExternalMajorSpotService externalMajorSpotService;
    private final OfficialSpotInfoService officialSpotInfoService;

    public SpotController(SpotService spotService,
            SpotRecommendationService recommendationService,
            TravelPlanService travelPlanService,
            MessageSource messages,
            OpenMeteoWeatherService weatherService,
            SpotSelectionHistoryService selectionHistoryService,
            ExternalMajorSpotService externalMajorSpotService,
            OfficialSpotInfoService officialSpotInfoService) {
        this.spotService = spotService;
        this.recommendationService = recommendationService;
        this.travelPlanService = travelPlanService;
        this.messages = messages;
        this.weatherService = weatherService;
        this.selectionHistoryService = selectionHistoryService;
        this.externalMajorSpotService = externalMajorSpotService;
        this.officialSpotInfoService = officialSpotInfoService;
    }

    /** 条件入力画面（1-1-1）。 */
    @GetMapping
    public String index(HttpSession session, Model model) {
        if (!SessionUser.isLoggedIn(session)) {
            return "redirect:/login";
        }
        String language = SessionUser.language(session);
        List<String> selectedAreas = OkinawaAreas.allNames();
        populateSearchForm(model, selectedAreas, "", "major", null, "", language, null);
        return "spot/index";
    }

    /** スポット一覧／地図画面（1-2-1）。 */
    @GetMapping("/results")
    public String results(@RequestParam(name = "area", required = false) List<String> areaParams,
            @RequestParam(name = AREA_SUBMITTED_KEY, required = false) String areaSubmitted,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "major") String spotType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate travelDate,
            @RequestParam(required = false) String preference,
            HttpSession session, Model model) {
        if (!SessionUser.isLoggedIn(session)) {
            return "redirect:/login";
        }

        String language = SessionUser.language(session);
        if (!"local".equals(spotType) && !"major".equals(spotType)) spotType = "major";
        String safeCategory = category == null ? "" : category.trim();
        String safePreference = preference == null ? "" : preference;

        List<String> requested = areaParams == null ? List.of() : areaParams;
        List<String> selectedAreas = OkinawaAreas.normalizeSelection(requested);
        if (selectedAreas.isEmpty()) {
            if ("1".equals(areaSubmitted)) {
                // フォームで1つも選ばずに検索した場合は、検索画面へ戻して入力を促します。
                populateSearchForm(model, List.of(), safeCategory, spotType, travelDate,
                        safePreference, language, message("spot.area.required"));
                return "spot/index";
            }
            // area パラメータなし・空の従来URL・無効値だけのURLは、全26市町村を対象にします。
            selectedAreas = OkinawaAreas.allNames();
        }

        // メモ: 詳細画面などから戻ったときも複数選択を保てるよう、最後の選択をセッションに保存します。
        session.setAttribute(AREA_SESSION_KEY, List.copyOf(selectedAreas));
        session.setAttribute("spotSearchUrl",
                "/spots/results?" + searchQuery(selectedAreas, safeCategory, spotType,
                        travelDate, safePreference));

        List<SpotRecommendationView> recommendations = recommendationService.recommend(
                new SpotRecommendationRequest(null, safeCategory, spotType, travelDate,
                        safePreference, language, SessionUser.userId(session), selectedAreas));
        List<ExternalMajorCandidateView> externalCandidates = List.of();
        if ("major".equals(spotType)) {
            externalCandidates = externalMajorSpotService.search(selectedAreas, language, safeCategory);
        }
        if ("major".equals(spotType) && externalCandidates.isEmpty()) {
            model.addAttribute("externalFallback", true);
        }
        model.addAttribute("recommendations", recommendations);
        model.addAttribute("recommendationBySpotId", recommendations.stream()
                .collect(Collectors.toMap(item -> item.spot().id(), Function.identity())));
        model.addAttribute("spots", recommendations.stream().map(SpotRecommendationView::spot).toList());
        model.addAttribute("externalCandidates", externalCandidates);
        model.addAttribute("resultCount", externalCandidates.size() + recommendations.size());
        boolean allAreas = selectedAreas.size() == OkinawaAreas.all().size();
        model.addAttribute("area", allAreas ? "" : String.join("・", selectedAreas));
        model.addAttribute("category", safeCategory);
        model.addAttribute("spotType", spotType);
        model.addAttribute("travelDate", travelDate == null ? "" : travelDate);
        model.addAttribute("preference", safePreference);
        model.addAttribute("selectedIds", selectedIds(session));
        populateSearchForm(model, selectedAreas, safeCategory, spotType, travelDate,
                safePreference, language, null);
        return "spot/results";
    }

    /** 外部候補の詳細を開く前に再取得し、既存の整数IDへupsertします。 */
    @GetMapping("/external/{source}/{externalId}")
    public String externalDetail(@PathVariable String source, @PathVariable String externalId,
            HttpSession session) {
        if (!SessionUser.isLoggedIn(session)) {
            return "redirect:/login";
        }
        return externalMajorSpotService.detailToSpot(source, externalId, SessionUser.language(session))
                .map(id -> "redirect:/spots/" + id)
                .orElse("spot/external-not-found");
    }

    /** スポット詳細画面（1-3-1）。 */
    @GetMapping("/{id}")
    public String detail(@PathVariable Integer id, HttpSession session, Model model) {
        if (!SessionUser.isLoggedIn(session)) {
            return "redirect:/login";
        }

        String language = SessionUser.language(session);
        spotService.findActive(id).ifPresent(officialSpotInfoService::refresh);
        SpotView spot = spotService.view(id, language)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("spot", spot);
        model.addAttribute("selected", selectedIds(session).contains(id));
        List<WeatherForecast> forecasts = weatherService.forecast(spot.latitude(), spot.longitude());
        model.addAttribute("weatherForecasts", forecasts);
        model.addAttribute("weatherUnavailable", forecasts.isEmpty());
        model.addAttribute("backToResults",
                session.getAttribute("spotSearchUrl") == null ? "/spots/results" :
                        session.getAttribute("spotSearchUrl"));
        return "spot/detail";
    }

    private static String searchQuery(List<String> areas, String category, String spotType,
            LocalDate travelDate, String preference) {
        StringBuilder query = new StringBuilder("areaSubmitted=1");
        for (String area : areas) {
            query.append("&area=").append(java.net.URLEncoder.encode(area,
                    java.nio.charset.StandardCharsets.UTF_8));
        }
        if (category != null && !category.isBlank()) query.append("&category=")
                .append(java.net.URLEncoder.encode(category, java.nio.charset.StandardCharsets.UTF_8));
        query.append("&spotType=").append(java.net.URLEncoder.encode(
                spotType == null ? "major" : spotType, java.nio.charset.StandardCharsets.UTF_8));
        if (travelDate != null) query.append("&travelDate=").append(travelDate);
        if (preference != null && !preference.isBlank()) query.append("&preference=")
                .append(java.net.URLEncoder.encode(preference, java.nio.charset.StandardCharsets.UTF_8));
        return query.toString();
    }

    /** 詳細画面のチェックボックスで、旅行プランに入れるスポットを切り替えます。 */
    @PostMapping("/selection")
    public String toggleSelection(@RequestParam Integer spotId, HttpSession session) {
        if (!SessionUser.isLoggedIn(session)) {
            return "redirect:/login";
        }
        spotService.findActive(spotId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        Set<Integer> selected = selectedIds(session);
        if (!selected.add(spotId)) {
            selected.remove(spotId);
        } else {
            Integer userId = SessionUser.userId(session);
            if (userId == null) return "redirect:/login";
            selectionHistoryService.recordSelection(userId, spotId);
        }
        session.setAttribute(SELECTION_KEY, selected);
        return "redirect:/spots/" + spotId;
    }

    /** 日数選択画面（1-4-1）。 */
    @GetMapping("/days")
    public String days(HttpSession session, Model model) {
        if (!SessionUser.isLoggedIn(session)) {
            return "redirect:/login";
        }
        return showDays(session, model);
    }

    /** 選択スポットと日数からモデルコースを作成する画面遷移（1-5-1）。 */
    @PostMapping("/plan")
    public String generate(@RequestParam(required = false) Integer days,
            HttpSession session, Model model) {
        if (!SessionUser.isLoggedIn(session)) {
            return "redirect:/login";
        }

        if (days == null || days < 1 || days > MAX_DAYS) {
            model.addAttribute("error", message("spot.days.required"));
            return showDays(session, model);
        }

        List<Integer> spotIds = new ArrayList<>(selectedIds(session));
        if (spotIds.isEmpty()) {
            model.addAttribute("error", message("spot.days.empty"));
            return showDays(session, model);
        }

        Integer userId = SessionUser.userId(session);
        if (userId == null) {
            return "redirect:/login";
        }

        try {
            TravelPlanView plan = travelPlanService.generate(
                    userId, spotIds, days, SessionUser.language(session));
            return "redirect:/spots/plan/" + plan.id();
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", message("spot.days.empty"));
            return showDays(session, model);
        } catch (DataAccessException e) {
            logger.error("旅行プランを保存できませんでした。", e);
            model.addAttribute("error", message("spot.plan.failed"));
            return showDays(session, model);
        }
    }

    /** 保存済みの旅行プラン表示画面（1-5-1）。 */
    @GetMapping("/plan/{id}")
    public String plan(@PathVariable Integer id, HttpSession session, Model model) {
        if (!SessionUser.isLoggedIn(session)) {
            return "redirect:/login";
        }

        try {
            TravelPlanView plan = travelPlanService.load(
                    id, SessionUser.userId(session), SessionUser.language(session));
            model.addAttribute("plan", plan);
            return "spot/plan";
        } catch (NoSuchElementException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    /** 日数選択画面の選択肢です。表示言語に合わせた文言を入れておきます。 */
    private record DayOption(int value, String label) {
    }

    private String showDays(HttpSession session, Model model) {
        // メモ: 入力エラーで画面を再表示するときも、選択スポットと日数候補を戻します。
        String language = SessionUser.language(session);
        model.addAttribute("spots", spotService.viewsByIds(selectedIds(session), language));
        model.addAttribute("dayOptions", List.of(
                new DayOption(1, message("spot.days.day1")),
                new DayOption(2, message("spot.days.day2")),
                new DayOption(3, message("spot.days.day3")),
                new DayOption(4, message("spot.days.day4"))));
        return "spot/days";
    }

    private String message(String key) {
        return messages.getMessage(key, null, key, LocaleContextHolder.getLocale());
    }

    private List<String> sessionSelectedAreas(HttpSession session) {
        Object value = session.getAttribute(AREA_SESSION_KEY);
        if (value instanceof Iterable<?> stored) {
            List<String> names = new ArrayList<>();
            for (Object item : stored) {
                if (item instanceof String name) {
                    names.add(name);
                }
            }
            return OkinawaAreas.normalizeSelection(names);
        }
        return List.of();
    }

    private void populateSearchForm(Model model, List<String> selectedAreas, String category,
            String spotType, LocalDate travelDate, String preference, String language,
            String error) {
        List<String> normalized = OkinawaAreas.normalizeSelection(selectedAreas);
        model.addAttribute("areas", spotService.areas());
        model.addAttribute("areaGroups", spotService.areaGroups(normalized, language));
        model.addAttribute("selectedAreas", normalized);
        model.addAttribute("selectedAreaCount", normalized.size());
        model.addAttribute("categories", spotService.categoryOptions(language));
        model.addAttribute("selectedCategory", category == null ? "" : category);
        model.addAttribute("spotType", spotType == null ? "major" : spotType);
        model.addAttribute("travelDate", travelDate);
        model.addAttribute("preference", preference == null ? "" : preference);
        model.addAttribute("currentLanguage", language);
        model.addAttribute("areaError", error);
    }

    private static Set<Integer> selectedIds(HttpSession session) {
        // メモ: セッション値を型確認して読み、破損・古い値を選択一覧へ混ぜません。
        Object value = session.getAttribute(SELECTION_KEY);
        Set<Integer> result = new LinkedHashSet<>();
        if (value instanceof Set<?> stored) {
            for (Object item : stored) {
                if (item instanceof Integer id) {
                    result.add(id);
                }
            }
        }
        return result;
    }
}
