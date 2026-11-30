package io.github.inankova.triage.llm.internal;

import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.llm.LlmResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * A manual smoke test of the gateway against the real model (ROADMAP P3.1). It exists only with the {@code smoke}
 * profile, which turns the web server off. Combine it with a provider profile:
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,smoke"
 * </pre>
 *
 * <p>It asks for one word, logs the answer with its tokens and latency, and leaves the call in {@code llm_call}. If
 * Ollama isn't running, the command fails and the failed call is logged too.
 */
@Component
@Profile("smoke")
class LlmSmokeCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LlmSmokeCommand.class);

    private final LlmGateway gateway;

    LlmSmokeCommand(LlmGateway gateway) {
        this.gateway = gateway;
    }

    @Override
    public void run(ApplicationArguments args) {
        LlmResponse response = gateway.chat(
                new LlmRequest("smoke", null, "You answer with exactly one word.", "Reply with the word pong."));
        log.info(
                "Smoke call #{} to {}: \"{}\" ({} tokens in, {} out, {} ms, ${})",
                response.callId(),
                response.model(),
                response.text().strip(),
                response.inputTokens(),
                response.outputTokens(),
                response.latency().toMillis(),
                response.costUsd().toPlainString());
    }
}
