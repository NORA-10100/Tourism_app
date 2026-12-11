package com.example.kakeibo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import com.example.kakeibo.repository.UserRepository;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:registration_validation;MODE=Oracle;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "vita.currency.remote-enabled=false"
})
@AutoConfigureMockMvc
// メモ: ほかの入力を正しく揃え、登録エラーを原因ごとに独立して確認します。
class RegistrationValidationIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;

    // メモ: エラーが画面に表示され、DBの登録件数が増えないことを確認します。
    private void rejects(String username, String email, String password,
            String confirmPassword, String expectedError) throws Exception {
        long before = users.count();

        mvc.perform(post("/register").with(csrf())
                .param("username", username)
                .param("email", email)
                .param("password", password)
                .param("confirmPassword", confirmPassword))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attribute("error", expectedError))
                .andExpect(content().string(containsString(expectedError)))
                .andExpect(content().string(containsString("name=\"username\"")))
                .andExpect(content().string(not(containsString("Whitelabel Error Page"))))
                .andExpect(content().string(not(containsString("org.springframework."))))
                .andExpect(content().string(not(containsString("\tat "))));

        assertEquals(before, users.count(), "入力エラーで利用者が保存されていないこと");
    }

    @Test
    void invalidEmailAndWeakPasswordAreRejectedIndependently() throws Exception {
        rejects("旅行者", "invalid", "Travel123", "Travel123",
                "メールアドレスの形式を確認してください。");
        rejects("旅行者", "qa-weak@example.com", "weak", "weak",
                "パスワードは8～16文字で、大文字・小文字・数字を含めてください。");
    }

    @Test
    void everyRequiredFieldIsRejectedWhenBlank() throws Exception {
        rejects("", "qa-no-name@example.com", "Travel123", "Travel123",
                "ユーザー名は1～15文字で入力してください。");
        rejects("旅行者", "", "Travel123", "Travel123",
                "メールアドレスの形式を確認してください。");
        rejects("旅行者", "qa-no-password@example.com", "", "Travel123",
                "パスワードは8～16文字で、大文字・小文字・数字を含めてください。");
        rejects("旅行者", "qa-no-confirm@example.com", "Travel123", "",
                "確認用パスワードが一致しません。");
    }

    @Test
    void mismatchedConfirmationIsRejected() throws Exception {
        rejects("旅行者", "qa-mismatch@example.com", "Travel123", "Travel124",
                "確認用パスワードが一致しません。");
    }
}
