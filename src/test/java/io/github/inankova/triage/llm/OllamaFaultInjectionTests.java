package io.github.inankova.triage.llm;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.github.inankova.triage.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Fault injection through the real Ollama client (ROADMAP P6.5): a WireMock server stands in for an Ollama that takes
 * the request and then hangs. The default {@code local} profile is active, so the whole path runs (gateway, circuit
 * breaker, Spring AI's Ollama client with our read timeout, HTTP), with no Ollama needed.
 */
@SpringBootTest(properties = "triage.llm.read-timeout=200ms")
@Import(TestcontainersConfiguration.class)
class OllamaFaultInjectionTests {

    /** An Ollama stuck on a request: far longer than the 200 ms read timeout. */
    private static final int HANG_MILLIS = 5_000;

    private static final WireMockServer ollama =
            new WireMockServer(wireMockConfig().dynamicPort());

    static {
        ollama.start(); // before the Spring context reads its URL below
    }

    @DynamicPropertySource
    static void pointOllamaAtWireMock(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.ollama.base-url", ollama::baseUrl);
    }

    @AfterAll
    static void stopWireMock() {
        ollama.stop();
    }

    private static final LlmRequest REQUEST =
            new LlmRequest("smoke", "v1", "You answer with one word.", "Reply with the word pong.");

    private final LlmGateway gateway;

    private final JdbcClient jdbc;

    OllamaFaultInjectionTests(@Autowired LlmGateway gateway, @Autowired JdbcClient jdbc) {
        this.gateway = gateway;
        this.jdbc = jdbc;
    }

    @Test
    void aHungOllamaTimesOutAndThenTheCircuitOpens() {
        ollama.stubFor(post(urlEqualTo("/api/chat"))
                .willReturn(aResponse()
                        .withFixedDelay(HANG_MILLIS)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"model": "llama3.2", "message": {"role": "assistant", "content": "pong"},
                                 "done": true, "prompt_eval_count": 10, "eval_count": 1}""")));

        // Each call fails at the 200 ms read timeout instead of waiting for the answer, and is logged as an error.
        for (int call = 1; call <= 5; call++) {
            LlmException failure = catchThrowableOfType(LlmException.class, () -> gateway.chat(REQUEST));
            assertThat(latencyMillis(failure.callId())).isLessThan(HANG_MILLIS);
        }

        // Five failures in a row open the circuit: the next call fails at once, without a request to Ollama. Five
        // requests for five calls also show that nothing retries behind the gateway's back (spring.ai.retry).
        assertThatExceptionOfType(LlmUnavailableException.class).isThrownBy(() -> gateway.chat(REQUEST));
        ollama.verify(5, postRequestedFor(urlEqualTo("/api/chat")));
    }

    private long latencyMillis(long callId) {
        return jdbc.sql("SELECT latency_ms FROM llm_call WHERE id = :id AND status = 'ERROR'")
                .param("id", callId)
                .query(Long.class)
                .single();
    }
}
