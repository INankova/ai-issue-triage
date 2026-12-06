package io.github.inankova.triage.web;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * The rate limit of the public demo (ROADMAP P8.4), only when {@code triage.demo.requests-per-second} is set, as the
 * {@code demo} profile does. Without it, as on your own machine, there is no limit.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class DemoConfiguration {

    @Bean
    @ConditionalOnProperty(name = "triage.demo.requests-per-second")
    FilterRegistrationBean<RateLimitFilter> rateLimitFilter(
            @Value("${triage.demo.requests-per-second}") int requestsPerSecond) {
        RateLimiter limiter = RateLimiter.of(
                "http",
                RateLimiterConfig.custom()
                        .limitForPeriod(requestsPerSecond)
                        .limitRefreshPeriod(Duration.ofSeconds(1))
                        .timeoutDuration(Duration.ZERO) // answer 429 at once instead of holding the request
                        .build());
        FilterRegistrationBean<RateLimitFilter> registration =
                new FilterRegistrationBean<>(new RateLimitFilter(limiter));
        // Before every other filter, Spring Security's too, so even a request it answers itself is counted.
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
