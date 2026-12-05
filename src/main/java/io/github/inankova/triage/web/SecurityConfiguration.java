package io.github.inankova.triage.web;

import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.provisioning.UserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;

/**
 * Who may do what (ROADMAP P4.5, DESIGN §13). Anyone may read every page except the admin pages under {@code /admin}
 * (P6.2), which are for reviewers only. Accepting or correcting a classification, and drafting, approving or rejecting
 * a reply (P7.3), need a signed-in reviewer and the CSRF token, which Spring Security checks on every POST. Thymeleaf adds the token
 * to each form that uses {@code th:action}, and htmx sends it along with the form's fields. GitHub's webhook endpoint
 * is the exception: it takes anonymous POSTs without the token and checks their signature instead (P6.4).
 *
 * <p>Only in a web application: the command profiles, such as {@code eval}, run without a web server, where the
 * {@link HttpSecurity} this needs doesn't exist (P4.6 found that it stopped them from starting).
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties(ReviewerProperties.class)
class SecurityConfiguration {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfiguration.class);

    /** The role that may accept or correct; Spring Security stores it as the authority {@code ROLE_REVIEWER}. */
    static final String REVIEWER = "REVIEWER";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(requests -> requests
                        // The admin pages, reading too: job errors can name hosts and ports. First, because the
                        // first rule that matches a request decides.
                        .requestMatchers("/admin/**")
                        .hasRole(REVIEWER)
                        // Read-only browsing for everyone, and the error page whatever request failed.
                        .requestMatchers(HttpMethod.GET, "/**")
                        .permitAll()
                        .requestMatchers("/error")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/issues/*/results/*/accept", "/issues/*/results/*/correct")
                        .hasRole(REVIEWER)
                        // Reply drafts (P7.3). Drafting calls the model, so anonymous visitors can't start it.
                        .requestMatchers(
                                HttpMethod.POST,
                                "/issues/*/replies",
                                "/issues/*/replies/*/approve",
                                "/issues/*/replies/*/reject")
                        .hasRole(REVIEWER)
                        // GitHub's webhook deliveries (P6.4). GitHub can't sign in, so the signature check decides.
                        .requestMatchers(HttpMethod.POST, GitHubWebhookController.PATH)
                        .permitAll()
                        // Anything else, such as a PUT or a POST to an unknown path: nobody.
                        .anyRequest()
                        .denyAll())
                // GitHub can't send a CSRF token either. It isn't needed there: CSRF abuses a signed-in browser's
                // cookies, and the webhook trusts no cookie, only the signature.
                .csrf(csrf -> csrf.ignoringRequestMatchers(GitHubWebhookController.PATH))
                .formLogin(form ->
                        form.loginPage("/login").defaultSuccessUrl("/queue").permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/issues"))
                .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(signIn()));
        return http.build();
    }

    /**
     * Where a visitor goes who tried a reviewer action. A form post is redirected to the sign-in page. An htmx request
     * gets 401 instead: htmx would follow a redirect itself and swap the sign-in page into the review panel. The
     * {@code HX-Redirect} header asks htmx to open the sign-in page as a whole page.
     */
    private static AuthenticationEntryPoint signIn() {
        LoginUrlAuthenticationEntryPoint signInPage = new LoginUrlAuthenticationEntryPoint("/login");
        return (request, response, exception) -> {
            if ("true".equals(request.getHeader("HX-Request"))) {
                response.setHeader("HX-Redirect", "/login");
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            } else {
                signInPage.commence(request, response, exception);
            }
        };
    }

    /**
     * The one reviewer account, with its password hashed at startup. Without a password there is no account: nobody
     * can sign in, and the app is read-only. There is no fallback password, because a known one would let anyone in.
     */
    @Bean
    UserDetailsManager reviewers(ReviewerProperties reviewer, PasswordEncoder passwordEncoder) {
        InMemoryUserDetailsManager users = new InMemoryUserDetailsManager();
        if (!reviewer.hasPassword()) {
            log.warn("TRIAGE_REVIEWER_PASSWORD is not set, so nobody can sign in and the review actions are off");
            return users;
        }
        users.createUser(User.withUsername(reviewer.username())
                .password(passwordEncoder.encode(reviewer.password()))
                .roles(REVIEWER)
                .build());
        return users;
    }

    /** Hashes with BCrypt and stores the algorithm's name in front, as in {@code {bcrypt}$2a$10$...}. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
