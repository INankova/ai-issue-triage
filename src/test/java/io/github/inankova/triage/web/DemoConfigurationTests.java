package io.github.inankova.triage.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.Ordered;

/** When the rate limit exists (ROADMAP P8.4): only when a limit is set, as the demo profile does. */
class DemoConfigurationTests {

    private final WebApplicationContextRunner webApplication =
            new WebApplicationContextRunner().withUserConfiguration(DemoConfiguration.class);

    @Test
    void hasNoRateLimitUnlessOneIsSet() {
        webApplication.run(context -> assertThat(context).doesNotHaveBean(FilterRegistrationBean.class));
    }

    @Test
    void limitsEveryRequestBeforeAnyOtherFilterWhenALimitIsSet() {
        webApplication.withPropertyValues("triage.demo.requests-per-second=20").run(context -> {
            FilterRegistrationBean<?> registration = context.getBean(FilterRegistrationBean.class);
            assertThat(registration.getFilter()).isInstanceOf(RateLimitFilter.class);
            // First, so even a request that Spring Security answers itself counts.
            assertThat(registration.getOrder()).isEqualTo(Ordered.HIGHEST_PRECEDENCE);
        });
    }
}
