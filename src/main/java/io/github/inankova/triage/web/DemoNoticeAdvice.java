package io.github.inankova.triage.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Tells every page whether it is the public demo (ROADMAP P8.4), so the header can say so and leave out the sign-in
 * link: the demo has no reviewer account.
 */
@ControllerAdvice
class DemoNoticeAdvice {

    private final boolean demo;

    DemoNoticeAdvice(@Value("${triage.demo.enabled:false}") boolean demo) {
        this.demo = demo;
    }

    @ModelAttribute("demo")
    boolean demo() {
        return demo;
    }
}
