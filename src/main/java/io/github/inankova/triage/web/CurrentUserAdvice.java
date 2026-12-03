package io.github.inankova.triage.web;

import java.security.Principal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Adds who is signed in to every page's model, for the header and the review panel (ROADMAP P4.5). For an anonymous
 * visitor Spring Security gives no principal, so both parameters are {@code null}.
 */
@ControllerAdvice
class CurrentUserAdvice {

    /** The signed-in user's name, or {@code null} for an anonymous visitor. */
    @ModelAttribute("user")
    String user(Principal principal) {
        return principal == null ? null : principal.getName();
    }

    /** Whether to show the review forms: only to someone with the reviewer role. */
    @ModelAttribute("canReview")
    boolean canReview(Authentication authentication) {
        return authentication != null
                && authentication.getAuthorities().stream()
                        .anyMatch(authority ->
                                ("ROLE_" + SecurityConfiguration.REVIEWER).equals(authority.getAuthority()));
    }
}
