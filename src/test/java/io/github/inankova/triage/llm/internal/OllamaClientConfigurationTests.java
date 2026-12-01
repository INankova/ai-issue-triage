package io.github.inankova.triage.llm.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;

/** The Ollama client with its own read timeout, only when Ollama is the chat model (P3.6). */
class OllamaClientConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(OllamaClientConfiguration.class)
            .withBean(RestClient.Builder.class, RestClient::builder)
            .withBean(
                    LlmProperties.class,
                    () -> new LlmProperties("ollama", BigDecimal.ZERO, BigDecimal.ZERO, Duration.ofMinutes(3), null));

    @Test
    void createsTheOllamaClientWhenOllamaIsTheChatModel() {
        contextRunner
                .withPropertyValues("spring.ai.model.chat=ollama")
                .run(context -> assertThat(context).hasSingleBean(OllamaApi.class));
    }

    @Test
    void staysOutOfTheWayForAnotherChatModel() {
        contextRunner
                .withPropertyValues("spring.ai.model.chat=none")
                .run(context -> assertThat(context).doesNotHaveBean(OllamaApi.class));
    }

    @Test
    void waitsThreeMinutesForAnAnswerByDefault() {
        assertThat(new LlmProperties(null, null, null, null, null).readTimeout())
                .isEqualTo(Duration.ofMinutes(3));
    }
}
