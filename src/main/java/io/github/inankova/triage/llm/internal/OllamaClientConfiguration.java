package io.github.inankova.triage.llm.internal;

import java.time.Duration;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Gives the Ollama client its own, longer read timeout (P3.6). Spring AI would otherwise build it from the app's
 * shared {@link RestClient.Builder}, whose 30 s read timeout suits GitHub but cuts off a local model that needs a minute
 * for a long issue. Spring AI backs off when an {@link OllamaApi} bean already exists, so this one replaces its default.
 *
 * <p>Only when Ollama is the chat model: with another provider, or with the model switched off in tests
 * ({@code spring.ai.model.chat=none}), this configuration does nothing.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "ollama", matchIfMissing = true)
class OllamaClientConfiguration {

    /** Connecting to a local server is quick; only the answer is slow. */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    @Bean
    OllamaApi ollamaApi(
            @Value("${spring.ai.ollama.base-url:http://localhost:11434}") String baseUrl,
            RestClient.Builder restClientBuilder,
            LlmProperties properties) {
        ClientHttpRequestFactory requestFactory = ClientHttpRequestFactoryBuilder.detect()
                .build(HttpClientSettings.defaults().withTimeouts(CONNECT_TIMEOUT, properties.readTimeout()));
        return OllamaApi.builder()
                .baseUrl(baseUrl)
                .restClientBuilder(restClientBuilder.requestFactory(requestFactory))
                .build();
    }
}
