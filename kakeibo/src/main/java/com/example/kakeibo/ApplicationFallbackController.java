package com.example.kakeibo;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

import com.example.kakeibo.common.SessionUser;

import jakarta.servlet.http.HttpSession;

@Controller
public class ApplicationFallbackController {

    @GetMapping({"/{path:[^.]+}", "/{first:[^.]+}/{second:[^.]+}"})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String notFound(HttpSession session, Model model) {
        model.addAttribute("currentLanguage", SessionUser.language(session));
        return "error";
    }
}
