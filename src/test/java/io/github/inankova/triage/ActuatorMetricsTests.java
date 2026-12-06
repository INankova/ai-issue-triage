package io.github.inankova.triage;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The local profile serves the metrics for Prometheus (DESIGN §15, ROADMAP P8.1). Tests leave out the Prometheus
 * registry unless asked, so {@link AutoConfigureMetrics} brings it back.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureMetrics
class ActuatorMetricsTests {

    private final MockMvc mockMvc;

    ActuatorMetricsTests(@Autowired MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void servesTheAppsOwnMetricsInPrometheusFormat() throws Exception {
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                // Prometheus writes the dots of a metric's name as underscores.
                .andExpect(content().string(containsString("github_ratelimit_remaining")))
                .andExpect(content().string(containsString("resilience4j_circuitbreaker_state")));
    }
}
