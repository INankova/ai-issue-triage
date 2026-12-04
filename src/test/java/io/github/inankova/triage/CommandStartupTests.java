package io.github.inankova.triage;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.context.WebApplicationContext;

/**
 * The command profiles, such as {@code eval}, {@code import} and {@code review-export}, run without a web server
 * ({@code web-application-type: none}). The security configuration of P4.5 needed web-only beans and stopped them all
 * from starting; this test starts the app the way those commands do.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "spring.main.web-application-type=none")
class CommandStartupTests {

    private final ApplicationContext context;

    CommandStartupTests(@Autowired ApplicationContext context) {
        this.context = context;
    }

    @Test
    void startsWithoutAWebServerWebSecurityOrJobWorkers() {
        assertThat(context).isNotInstanceOf(WebApplicationContext.class);
        assertThat(context.getBeanNamesForType(SecurityFilterChain.class)).isEmpty();
        assertThat(context.containsBean("jobDispatcher")).isFalse(); // commands run no background jobs (P6.1)
    }
}
