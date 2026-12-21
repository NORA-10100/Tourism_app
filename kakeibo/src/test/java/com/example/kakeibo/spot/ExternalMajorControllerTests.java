package com.example.kakeibo.spot;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ExternalMajorControllerTests {

    @Test
    void detailBackLinkUsesStoredSearchConditions() throws Exception {
        SpotService spotService = mock(SpotService.class);
        SpotView view = new SpotView(1, "テストスポット", "nature", "自然", "那覇市",
                null, null, 26.2, 127.7, "outdoor", null, null, null, null, null, null,
                null, null, null, null, null, null);
        when(spotService.view(1, "ja")).thenReturn(java.util.Optional.of(view));
        OpenMeteoWeatherService weather = mock(OpenMeteoWeatherService.class);
        when(weather.forecast(anyDouble(), anyDouble())).thenReturn(List.of());
        SpotController controller = new SpotController(spotService, mock(SpotRecommendationService.class),
                mock(TravelPlanService.class), mock(MessageSource.class), weather,
                mock(SpotSelectionHistoryService.class), mock(ExternalMajorSpotService.class),
                mock(OfficialSpotInfoService.class));
        MockHttpSession session = loggedInSession();
        session.setAttribute("spotSearchUrl", "/spots/results?area=那覇市&category=自然&spotType=major");

        MockMvcBuilders.standaloneSetup(controller).build()
                .perform(get("/spots/1").session(session))
                .andExpect(status().isOk())
                .andExpect(model().attribute("backToResults",
                        "/spots/results?area=那覇市&category=自然&spotType=major"));
    }

    @Test
    void externalFailureFallsBackToDatabaseMajorResults() throws Exception {
        SpotService spotService = mock(SpotService.class);
        SpotRecommendationService recommendationService = mock(SpotRecommendationService.class);
        TravelPlanService travelPlanService = mock(TravelPlanService.class);
        MessageSource messages = mock(MessageSource.class);
        OpenMeteoWeatherService weatherService = mock(OpenMeteoWeatherService.class);
        SpotSelectionHistoryService historyService = mock(SpotSelectionHistoryService.class);
        ExternalMajorSpotService externalService = mock(ExternalMajorSpotService.class);

        when(spotService.areas()).thenReturn(List.of("那覇市"));
        when(spotService.areaGroups(any(), any())).thenReturn(List.of());
        when(spotService.categoryOptions(any())).thenReturn(List.of());
        when(externalService.search(any())).thenReturn(List.of());
        SpotView dbSpot = new SpotView(1, "登録済みスポット", "nature", "自然", "那覇市",
                null, null, 26.2, 127.7, "outdoor", null, null, null, null, null, null,
                null, null, null, null, null, null);
        when(recommendationService.recommend(any())).thenReturn(List.of(
                new SpotRecommendationView(dbSpot, 80, List.of("登録情報"), true)));

        SpotController controller = new SpotController(spotService, recommendationService,
                travelPlanService, messages, weatherService, historyService, externalService,
                mock(OfficialSpotInfoService.class));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();
        MockHttpSession session = loggedInSession();

        mvc.perform(get("/spots/results")
                        .session(session)
                        .param("area", "那覇市")
                        .param("spotType", "major"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("externalFallback", true))
                .andExpect(model().attribute("spots", hasItem(dbSpot)));
    }

    @Test
    void failedExternalDetailRefreshShowsNotFoundMessageView() throws Exception {
        SpotController controller = controllerWithEmptyExternalService();
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();

        mvc.perform(get("/spots/external/opentripmap/missing").session(loggedInSession()))
                .andExpect(status().isOk())
                .andExpect(view().name("spot/external-not-found"));
    }

    private static SpotController controllerWithEmptyExternalService() {
        ExternalMajorSpotService externalService = mock(ExternalMajorSpotService.class);
        when(externalService.detailToSpot("opentripmap", "missing")).thenReturn(Optional.empty());
        return new SpotController(
                mock(SpotService.class), mock(SpotRecommendationService.class),
                mock(TravelPlanService.class), mock(MessageSource.class),
                mock(OpenMeteoWeatherService.class), mock(SpotSelectionHistoryService.class),
                externalService, mock(OfficialSpotInfoService.class));
    }

    private static MockHttpSession loggedInSession() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loggedIn", true);
        session.setAttribute("language", "ja");
        return session;
    }
}
