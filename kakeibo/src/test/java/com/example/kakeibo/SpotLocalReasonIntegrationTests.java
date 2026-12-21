package com.example.kakeibo;

import static org.hamcrest.Matchers.containsString;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.transaction.annotation.Transactional;

import com.example.kakeibo.spot.Spot;
import com.example.kakeibo.spot.SpotRepository;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:spot_local_reason;MODE=Oracle;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "vita.currency.remote-enabled=false",
    "opentripmap.api-key=",
    "gemini.api-key="
})
@AutoConfigureMockMvc
@Transactional
class SpotLocalReasonIntegrationTests {

    @Autowired MockMvc mvc;
    @Autowired SpotRepository spots;

    @Test
    void seedScriptContainsTheFourLocalDemoSpots() throws Exception {
        Path script = Path.of("../db/seed_local_spots.sql");
        String sql = Files.readString(script);
        assertThat(sql).contains("斎場御嶽", "古宇利島", "備瀬のフクギ並木", "やちむんの里");
        assertThat(sql).contains("t.delete_flag = 0");
        assertThat(sql.split("t.delete_flag = 0", -1).length - 1).isGreaterThanOrEqualTo(4);
    }

    @Test
    void localSearchDoesNotDependOnExternalCandidates() throws Exception {
        Spot local = new Spot("{\"ja\":\"南城市ローカルスポット\",\"en\":\"Local Spot\"}",
                "自然", "南城市", "local", "outdoor",
                new BigDecimal("26.174000"), new BigDecimal("127.820000"), null, null,
                "ローカルスポットの説明", "", 20, new BigDecimal("4.5"));
        spots.saveAndFlush(local);

        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loggedIn", true);
        session.setAttribute("language", "ja");
        session.setAttribute("expenseUserId", "user-1");

        mvc.perform(get("/spots/results").session(session)
                        .param("spotType", "local")
                        .param("area", "南城市")
                        .param("category", "")
                        .param("areaSubmitted", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("南城市ローカルスポット")));
    }

    @Test
    void localSpotShowsDatabaseBasedReasonWhenExternalKeysAreMissing() throws Exception {
        Spot local = new Spot("{\"ja\":\"テスト本地スポット\",\"en\":\"Test Local Spot\"}",
                "自然", "那覇市", "local", "outdoor",
                new BigDecimal("26.100000"), new BigDecimal("127.700000"), null, null,
                "綺麗な景色を眺められる静かな散歩道", "景色が素晴らしい",
                20, new BigDecimal("4.5"));
        spots.saveAndFlush(local);

        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loggedIn", true);
        session.setAttribute("language", "ja");
        session.setAttribute("expenseUserId", "user-1");

        mvc.perform(get("/spots/results").session(session)
                .param("spotType", "local")
                .param("area", "那覇市")
                .param("preference", "景色"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("テスト本地スポット")))
                .andExpect(content().string(containsString("希望に合う登録情報")))
                .andExpect(content().string(containsString("景色")))
                .andExpect(content().string(containsString("根拠情報なし")));
    }
}
