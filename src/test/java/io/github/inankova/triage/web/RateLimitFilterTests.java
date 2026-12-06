package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * The demo's rate limit (ROADMAP P8.4, DESIGN §13). The limiter allows two requests a minute, so a test never reaches
 * the next period.
 */
class RateLimitFilterTests {

    private final RateLimitFilter filter = new RateLimitFilter(RateLimiter.of(
            "test",
            RateLimiterConfig.custom()
                    .limitForPeriod(2)
                    .limitRefreshPeriod(Duration.ofMinutes(1))
                    .timeoutDuration(Duration.ZERO)
                    .build()));

    @Test
    void passesRequestsOnUntilTheLimitIsUsedUp() throws Exception {
        assertThat(send("/issues").getStatus()).isEqualTo(200);
        assertThat(send("/issues/52924").getStatus()).isEqualTo(200);
    }

    @Test
    void turnsAwayTheRequestOverTheLimitWithoutHandlingIt() throws Exception {
        send("/issues");
        send("/issues");

        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/issues"), response, chain);

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("1");
        assertThat(response.getContentAsString()).contains("Too many requests");
        assertThat(chain.getRequest()).isNull(); // the request never reached the app
    }

    @Test
    void neverLimitsTheHealthCheck() throws Exception {
        // The host checks the health every few seconds and restarts an app whose check fails.
        send("/issues");
        send("/issues");

        assertThat(send("/actuator/health").getStatus()).isEqualTo(200);
    }

    private MockHttpServletResponse send(String path) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", path), response, new MockFilterChain());
        return response;
    }
}
