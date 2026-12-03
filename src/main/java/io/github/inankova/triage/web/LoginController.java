package io.github.inankova.triage.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Shows the sign-in page (ROADMAP P4.5). Spring Security itself handles the form's POST to {@code /login}, and
 * {@code /logout}.
 */
@Controller
class LoginController {

    @GetMapping("/login")
    String login() {
        return "login";
    }
}
