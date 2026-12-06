package io.github.inankova.triage.llm.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.within;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.llm.LlmBudgetExceededException;
import io.github.inankova.triage.llm.LlmEmbeddings;
import io.github.inankova.triage.llm.LlmException;
import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.llm.LlmResponse;
import io.github.inankova.triage.llm.LlmUnavailableException;
import io.github.inankova.triage.llm.internal.LlmCallLog.LlmCall;
import io.github.inankova.triage.llm.internal.LlmCallLog.Status;
import io.github.inankova.triage.shared.ResilienceRegistries;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.embedding.EmbeddingResponseMetadata;
import org.springframework.ai.model.tool.StructuredOutputChatOptions;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The gateway with a stubbed {@link ChatModel} and {@link EmbeddingModel}, so no real model is called (CLAUDE.md), and
 * the real {@code llm_call} table, so the logged row is checked as stored (ROADMAP P3.1, P5.1).
 */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class SpringAiLlmGatewayTests {

    private static final Instant NOW = Instant.parse("2026-11-30T09:00:00Z");

    /** Local models are free. */
    private static final LlmProperties LOCAL =
            new LlmProperties("ollama", BigDecimal.ZERO, BigDecimal.ZERO, null, null);

    private static final LlmRequest REQUEST =
            new LlmRequest("smoke", "v1", "You answer with one word.", "Reply with the word pong.");

    private static final String SCHEMA = """
            {"type": "object", "properties": {"answer": {"type": "string"}}, "required": ["answer"]}""";

    private final JdbcClient jdbc;

    private final TestClock clock = new TestClock(NOW);

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    /** The embedding model the default profile uses: in process, so no provider and no price (P5.1). */
    private static final EmbeddingProperties EMBEDDING = new EmbeddingProperties("transformers", "all-MiniLM-L6-v2");

    /** Every prompt the stubbed model received. */
    private final List<Prompt> prompts = new ArrayList<>();

    /** Every request the stubbed embedding model received. */
    private final List<EmbeddingRequest> embeddingRequests = new ArrayList<>();

    SpringAiLlmGatewayTests(@Autowired JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Test
    void sendsTheSystemAndUserMessagesAndReturnsTheAnswer() {
        LlmResponse response =
                gateway(modelAnswering(() -> pong(1500, 200)), LOCAL).chat(REQUEST);

        Prompt prompt = prompts.getFirst();
        assertThat(prompt.getSystemMessage().getText()).isEqualTo("You answer with one word.");
        assertThat(prompt.getUserMessage().getText()).isEqualTo("Reply with the word pong.");
        assertThat(response.text()).isEqualTo("pong");
        assertThat(response.model()).isEqualTo("llama3.2:latest");
        assertThat(response.inputTokens()).isEqualTo(1500);
        assertThat(response.outputTokens()).isEqualTo(200);
        assertThat(response.latency()).isEqualTo(Duration.ofMillis(1500));
        assertThat(response.costUsd()).isEqualByComparingTo("0");
    }

    @Test
    void logsEveryCallWithTokensCostAndLatency() {
        // A hosted model at $2 per million input tokens and $10 per million output tokens:
        // 1,500 × 2 / 1,000,000 + 200 × 10 / 1,000,000 = 0.003 + 0.002 = $0.005.
        LlmProperties hosted = new LlmProperties("anthropic", new BigDecimal("2"), new BigDecimal("10"), null, null);

        LlmResponse response =
                gateway(modelAnswering(() -> pong(1500, 200)), hosted).chat(REQUEST);

        LoggedCall call = loggedCall(response.callId());
        assertThat(call.purpose()).isEqualTo("smoke");
        assertThat(call.provider()).isEqualTo("anthropic");
        assertThat(call.model()).isEqualTo("llama3.2:latest");
        assertThat(call.promptVersion()).isEqualTo("v1");
        assertThat(call.inputTokens()).isEqualTo(1500);
        assertThat(call.outputTokens()).isEqualTo(200);
        assertThat(call.costUsd()).isEqualByComparingTo("0.005");
        assertThat(response.costUsd()).isEqualByComparingTo("0.005");
        assertThat(call.latencyMs()).isEqualTo(1500);
        assertThat(call.status()).isEqualTo("OK");
        assertThat(call.error()).isNull();
        assertThat(call.createdAt()).isEqualTo(NOW); // when the call started
    }

    @Test
    void leavesOutAnEmptySystemMessage() {
        gateway(modelAnswering(() -> pong(10, 1)), LOCAL).chat(new LlmRequest("smoke", null, "", "Say pong."));

        assertThat(prompts.getFirst().getInstructions()).hasSize(1);
        assertThat(prompts.getFirst().getUserMessage().getText()).isEqualTo("Say pong.");
    }

    @Test
    void holdsTheAnswerToTheSchemaWhenTheProviderSupportsIt() {
        ChatModel ollama = modelAnswering(
                () -> pong(10, 1),
                OllamaChatOptions.builder().model("llama3.2").temperature(0.0).build());

        gateway(ollama, LOCAL).chat(REQUEST.withOutputSchema(SCHEMA));

        ChatOptions options = prompts.getFirst().getOptions();
        assertThat(options).isInstanceOf(StructuredOutputChatOptions.class);
        assertThat(((StructuredOutputChatOptions) options).getOutputSchema()).contains("\"answer\"");
        assertThat(options.getModel()).isEqualTo("llama3.2"); // the configured options are kept
        assertThat(options.getTemperature()).isEqualTo(0.0);
    }

    @Test
    void asksForAnotherModelWhenTheRequestNamesOne() {
        // The reply eval (P7.4) has drafts judged by a bigger model than the one that wrote them.
        ChatModel ollama = modelAnswering(
                () -> pong(10, 1),
                OllamaChatOptions.builder().model("llama3.2").temperature(0.0).build());

        gateway(ollama, LOCAL).chat(REQUEST.withOutputSchema(SCHEMA).withModel("llama3.1:8b"));

        ChatOptions options = prompts.getFirst().getOptions();
        assertThat(options.getModel()).isEqualTo("llama3.1:8b");
        assertThat(options.getTemperature()).isEqualTo(0.0); // the other configured options are kept
        assertThat(((StructuredOutputChatOptions) options).getOutputSchema()).contains("\"answer\"");
    }

    @Test
    void logsTheRequestedModelWhenTheCallFails() {
        ChatModel down = modelAnswering(() -> {
            throw new IllegalStateException("I/O error: Connection refused");
        });

        LlmException failure = catchThrowableOfType(
                LlmException.class, () -> gateway(down, LOCAL).chat(REQUEST.withModel("llama3.1:8b")));

        assertThat(loggedCall(failure.callId()).model()).isEqualTo("llama3.1:8b"); // not the configured llama3.2
    }

    @Test
    void sendsTheRequestWithoutTheSchemaWhenTheProviderCannotEnforceIt() {
        gateway(modelAnswering(() -> pong(10, 1)), LOCAL).chat(REQUEST.withOutputSchema(SCHEMA));

        assertThat(prompts.getFirst().getOptions() instanceof StructuredOutputChatOptions)
                .isFalse();
        assertThat(prompts.getFirst().getUserMessage().getText()).isEqualTo("Reply with the word pong.");
    }

    @Test
    void countsTokensAndCostInMetrics() {
        LlmProperties hosted = new LlmProperties("anthropic", new BigDecimal("2"), new BigDecimal("10"), null, null);

        gateway(modelAnswering(() -> pong(1500, 200)), hosted).chat(REQUEST);

        assertThat(meters.get("llm.tokens")
                        .tags("model", "llama3.2:latest", "purpose", "smoke", "type", "input")
                        .counter()
                        .count())
                .isEqualTo(1500);
        assertThat(meters.get("llm.tokens").tags("type", "output").counter().count())
                .isEqualTo(200);
        assertThat(meters.get("llm.cost.usd").tags("purpose", "smoke").counter().count())
                .isCloseTo(0.005, within(1e-9));
    }

    @Test
    void refusesACallOnceTodaysSpendingReachesTheDailyBudget() {
        // Earlier today: two hosted calls for $0.30 each, against a budget of $0.50.
        saveEarlierCall("2026-11-30T07:00:00Z", "0.30");
        saveEarlierCall("2026-11-30T08:30:00Z", "0.30");

        assertThatExceptionOfType(LlmBudgetExceededException.class)
                .isThrownBy(() -> gateway(modelAnswering(() -> pong(10, 1)), withBudget("0.50"))
                        .chat(REQUEST))
                .withMessageContaining("$0.60")
                .withMessageContaining("$0.50");
        assertThat(prompts).isEmpty(); // the model was never called
    }

    @Test
    void countsOnlyTheSpendingOfTheCurrentUtcDay() {
        saveEarlierCall("2026-11-29T23:59:59Z", "5.00"); // yesterday
        saveEarlierCall("2026-11-30T00:00:00Z", "0.10"); // today, from midnight

        gateway(modelAnswering(() -> pong(10, 1)), withBudget("0.50")).chat(REQUEST);

        assertThat(prompts).hasSize(1);
    }

    @Test
    void hasNoCapWhenNoBudgetIsSet() {
        saveEarlierCall("2026-11-30T07:00:00Z", "100.00");

        gateway(modelAnswering(() -> pong(10, 1)), LOCAL).chat(REQUEST);

        assertThat(prompts).hasSize(1);
    }

    @Test
    void logsAFailedCallAndThrows() {
        ChatModel down = modelAnswering(() -> {
            throw new IllegalStateException("I/O error: Connection refused");
        });

        LlmException failure = catchThrowableOfType(
                LlmException.class, () -> gateway(down, LOCAL).chat(REQUEST));

        assertThat(failure).hasMessageContaining("Connection refused").hasCauseInstanceOf(IllegalStateException.class);
        LoggedCall call = loggedCall(failure.callId());
        assertThat(call.status()).isEqualTo("ERROR");
        assertThat(call.error()).isEqualTo("IllegalStateException: I/O error: Connection refused");
        assertThat(call.model()).isEqualTo("llama3.2"); // no response, so the configured model
        assertThat(call.inputTokens()).isZero();
        assertThat(call.outputTokens()).isZero();
        assertThat(call.costUsd()).isEqualByComparingTo("0");
        assertThat(call.latencyMs()).isEqualTo(1500);
    }

    @Test
    void countsZeroTokensWhenTheModelReportsNoUsage() {
        LlmResponse response = gateway(
                        modelAnswering(() -> new ChatResponse(List.of(new Generation(new AssistantMessage("pong"))))),
                        LOCAL)
                .chat(REQUEST);

        assertThat(response.inputTokens()).isZero();
        assertThat(response.outputTokens()).isZero();
        assertThat(response.model()).isEqualTo("llama3.2");
    }

    @Test
    void embedsAllTextsInOneCallAndLogsTheCall() {
        float[] first = {0.1f, 0.2f};
        float[] second = {0.3f, 0.4f};
        EmbeddingModel model = embeddingModelAnswering(
                () -> new EmbeddingResponse(List.of(new Embedding(first, 0), new Embedding(second, 1))));

        LlmEmbeddings embeddings = gateway(model).embed("embedding", List.of("first issue", "second issue"));

        assertThat(embeddingRequests).hasSize(1); // one call for the whole batch
        assertThat(embeddingRequests.getFirst().getInstructions()).containsExactly("first issue", "second issue");
        assertThat(embeddings.vectors()).containsExactly(first, second);
        assertThat(embeddings.model()).isEqualTo("all-MiniLM-L6-v2"); // the model reported none, so the configured one
        LoggedCall call = loggedCall(embeddings.callId());
        assertThat(call.purpose()).isEqualTo("embedding");
        assertThat(call.provider()).isEqualTo("transformers");
        assertThat(call.model()).isEqualTo("all-MiniLM-L6-v2");
        assertThat(call.promptVersion()).isNull();
        assertThat(call.inputTokens()).isZero(); // the in-process ONNX model counts no tokens
        assertThat(call.outputTokens()).isZero();
        assertThat(call.costUsd()).isEqualByComparingTo("0");
        assertThat(call.latencyMs()).isEqualTo(1500);
        assertThat(call.status()).isEqualTo("OK");
    }

    @Test
    void logsTheModelAndTokensAProviderReportsForAnEmbedding() {
        EmbeddingModel model = embeddingModelAnswering(() -> new EmbeddingResponse(
                List.of(new Embedding(new float[] {0.5f}, 0)),
                new EmbeddingResponseMetadata("nomic-embed-text", new DefaultUsage(42, 0))));

        LlmEmbeddings embeddings = gateway(model).embed("embedding", List.of("an issue"));

        assertThat(embeddings.model()).isEqualTo("nomic-embed-text");
        assertThat(embeddings.inputTokens()).isEqualTo(42);
        assertThat(loggedCall(embeddings.callId()).inputTokens()).isEqualTo(42);
    }

    @Test
    void logsAFailedEmbeddingAndThrows() {
        EmbeddingModel broken = embeddingModelAnswering(() -> {
            throw new IllegalStateException("ONNX session failed");
        });

        LlmException failure =
                catchThrowableOfType(LlmException.class, () -> gateway(broken).embed("embedding", List.of("x")));

        LoggedCall call = loggedCall(failure.callId());
        assertThat(call.status()).isEqualTo("ERROR");
        assertThat(call.error()).isEqualTo("IllegalStateException: ONNX session failed");
        assertThat(call.model()).isEqualTo("all-MiniLM-L6-v2");
    }

    @Test
    void refusesToEmbedOnceTodaysSpendingReachesTheDailyBudget() {
        saveEarlierCall("2026-11-30T07:00:00Z", "0.60");
        EmbeddingModel model =
                embeddingModelAnswering(() -> new EmbeddingResponse(List.of(new Embedding(new float[] {0.5f}, 0))));

        assertThatExceptionOfType(LlmBudgetExceededException.class)
                .isThrownBy(() -> gateway(modelAnswering(() -> pong(10, 1)), Optional.of(model), withBudget("0.50"))
                        .embed("embedding", List.of("x")));
        assertThat(embeddingRequests).isEmpty();
    }

    @Test
    void saysWhatToConfigureWhenThereIsNoEmbeddingModel() {
        // Tests and commands can run with spring.ai.model.embedding=none, so no embedding model exists at all.
        SpringAiLlmGateway gateway = gateway(modelAnswering(() -> pong(10, 1)), Optional.empty(), LOCAL);

        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> gateway.embed("embedding", List.of("x")))
                .withMessageContaining("spring.ai.model.embedding");
    }

    @Test
    void refusesEveryChatCallWhenThereIsNoChatModel() {
        // The demo profile sets spring.ai.model.chat=none (P8.4): the server has no model, so nothing can call one.
        LlmResilience guard = new LlmResilience(
                new LlmResilienceProperties(null, null, null), LOCAL, ResilienceRegistries.publishingTo(meters), clock);
        SpringAiLlmGateway gateway = new SpringAiLlmGateway(
                Optional.empty(), Optional.empty(), new LlmCallLog(jdbc), LOCAL, EMBEDDING, clock, meters, guard);

        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> gateway.chat(REQUEST))
                .withMessageContaining("spring.ai.model.chat");
        // Refused before any call, so there is nothing to log.
        assertThat(jdbc.sql("SELECT count(*) FROM llm_call").query(Long.class).single())
                .isZero();
    }

    @Test
    void opensTheCircuitAfterRepeatedFailuresAndStopsCallingTheModel() {
        // Ollama is down. The circuit breaker judges the last 10 calls once there are at least 5 (ADR-0012).
        SpringAiLlmGateway gateway = gateway(modelDown(), LOCAL);
        failFiveTimes(gateway);

        assertThatExceptionOfType(LlmUnavailableException.class)
                .isThrownBy(() -> gateway.chat(REQUEST))
                .withMessageContaining("circuit breaker is open");
        assertThat(prompts).hasSize(5); // the sixth call never reached the model
        assertThat(loggedCallCount()).isEqualTo(5); // and, as it was never sent, it isn't logged either
        assertThat(meters.get("resilience4j.circuitbreaker.state")
                        .tags("name", "llm", "state", "open")
                        .gauge()
                        .value())
                .isEqualTo(1);
    }

    @Test
    void letsOneTrialCallThroughAfterTheOpenTimeAndClosesWhenItSucceeds() {
        AtomicBoolean down = new AtomicBoolean(true);
        SpringAiLlmGateway gateway = gateway(
                modelAnswering(() -> {
                    if (down.get()) {
                        throw new IllegalStateException("I/O error: Connection refused");
                    }
                    return pong(10, 1);
                }),
                LOCAL);
        failFiveTimes(gateway);
        down.set(false); // Ollama is back, but the circuit stays open until the open time has passed
        assertThatExceptionOfType(LlmUnavailableException.class).isThrownBy(() -> gateway.chat(REQUEST));

        clock.advance(Duration.ofSeconds(61)); // past the default open time of a minute
        gateway.chat(REQUEST); // the trial call succeeds, so the circuit closes
        gateway.chat(REQUEST);

        assertThat(prompts).hasSize(7);
    }

    @Test
    void opensAgainWhenTheTrialCallFails() {
        SpringAiLlmGateway gateway = gateway(modelDown(), LOCAL);
        failFiveTimes(gateway);

        clock.advance(Duration.ofSeconds(61));
        assertThatExceptionOfType(LlmException.class).isThrownBy(() -> gateway.chat(REQUEST)); // the trial call

        assertThatExceptionOfType(LlmUnavailableException.class).isThrownBy(() -> gateway.chat(REQUEST));
        assertThat(prompts).hasSize(6);
    }

    @Test
    void staysClosedWhileFewerThanHalfOfTheLastTenCallsFail() {
        // 4 failures in 10 calls, and never half of the calls so far: one bad answer now and then is no outage.
        Deque<Boolean> fails =
                new ArrayDeque<>(List.of(true, false, false, true, false, false, true, false, false, true, false));
        SpringAiLlmGateway gateway = gateway(
                modelAnswering(() -> {
                    if (fails.remove()) {
                        throw new IllegalStateException("HTTP 500 Internal Server Error");
                    }
                    return pong(10, 1);
                }),
                LOCAL);

        for (int call = 1; call <= 11; call++) {
            try {
                gateway.chat(REQUEST);
            } catch (LlmException expected) {
                // a failed call; an LlmUnavailableException would fail the test
            }
        }

        assertThat(prompts).hasSize(11);
    }

    @Test
    void refusesACallOverTheRateLimitWithoutSendingIt() {
        // A hosted provider limited to one call a minute, and no time to wait for the next minute.
        SpringAiLlmGateway gateway =
                gateway(modelAnswering(() -> pong(10, 1)), LOCAL, new LlmResilienceProperties(null, 1, Duration.ZERO));
        gateway.chat(REQUEST);

        assertThatExceptionOfType(LlmUnavailableException.class)
                .isThrownBy(() -> gateway.chat(REQUEST))
                .withMessageContaining("rate limit");
        assertThat(prompts).hasSize(1);
        assertThat(loggedCallCount()).isEqualTo(1);
        assertThat(meters.get("resilience4j.ratelimiter.available.permissions")
                        .tags("name", "llm")
                        .gauge()
                        .value())
                .isZero();
    }

    @Test
    void hasNoRateLimitUnlessOneIsSet() {
        // A local Ollama answers one call at a time anyway, so the local profile sets no limit.
        SpringAiLlmGateway gateway = gateway(modelAnswering(() -> pong(10, 1)), LOCAL);

        for (int call = 1; call <= 100; call++) {
            gateway.chat(REQUEST);
        }

        assertThat(prompts).hasSize(100);
        assertThat(meters.find("resilience4j.ratelimiter.available.permissions").gauge())
                .isNull();
    }

    /** A model that is down: every call fails as a stopped Ollama does. */
    private ChatModel modelDown() {
        return modelAnswering(() -> {
            throw new IllegalStateException("I/O error: Connection refused");
        });
    }

    /** Five failed calls: enough for the circuit breaker to judge, and all of them failures. */
    private static void failFiveTimes(SpringAiLlmGateway gateway) {
        for (int call = 1; call <= 5; call++) {
            assertThatExceptionOfType(LlmException.class).isThrownBy(() -> gateway.chat(REQUEST));
        }
    }

    private int loggedCallCount() {
        return jdbc.sql("SELECT count(*) FROM llm_call").query(Integer.class).single();
    }

    private static LlmProperties withBudget(String dailyBudgetUsd) {
        return new LlmProperties(
                "anthropic", new BigDecimal("2"), new BigDecimal("10"), null, new BigDecimal(dailyBudgetUsd));
    }

    /** A call logged earlier, as if by another request, with its cost. */
    private void saveEarlierCall(String startedAt, String costUsd) {
        new LlmCallLog(jdbc)
                .save(new LlmCall(
                        "triage",
                        "anthropic",
                        "claude",
                        "v1",
                        1500,
                        200,
                        new BigDecimal(costUsd),
                        1000,
                        Status.OK,
                        null,
                        Instant.parse(startedAt)));
    }

    private SpringAiLlmGateway gateway(ChatModel model, LlmProperties properties) {
        return gateway(model, Optional.empty(), properties);
    }

    /** A local gateway whose chat model isn't used, with this embedding model. */
    private SpringAiLlmGateway gateway(EmbeddingModel embeddingModel) {
        return gateway(modelAnswering(() -> pong(10, 1)), Optional.of(embeddingModel), LOCAL);
    }

    private SpringAiLlmGateway gateway(
            ChatModel model, Optional<EmbeddingModel> embeddingModel, LlmProperties properties) {
        return gateway(model, embeddingModel, properties, new LlmResilienceProperties(null, null, null));
    }

    private SpringAiLlmGateway gateway(ChatModel model, LlmProperties properties, LlmResilienceProperties resilience) {
        return gateway(model, Optional.empty(), properties, resilience);
    }

    /** A gateway with its own circuit breaker and rate limiter, which publish their state to {@link #meters}. */
    private SpringAiLlmGateway gateway(
            ChatModel model,
            Optional<EmbeddingModel> embeddingModel,
            LlmProperties properties,
            LlmResilienceProperties resilience) {
        LlmResilience guard =
                new LlmResilience(resilience, properties, ResilienceRegistries.publishingTo(meters), clock);
        return new SpringAiLlmGateway(
                Optional.of(model), embeddingModel, new LlmCallLog(jdbc), properties, EMBEDDING, clock, meters, guard);
    }

    /**
     * A stubbed embedding model. It records the request, takes 1.5 seconds of test time, then returns or throws
     * whatever {@code answer} does.
     */
    private EmbeddingModel embeddingModelAnswering(Supplier<EmbeddingResponse> answer) {
        return new EmbeddingModel() {
            @Override
            public EmbeddingResponse call(EmbeddingRequest request) {
                embeddingRequests.add(request);
                clock.advance(Duration.ofMillis(1500));
                return answer.get();
            }

            @Override
            public float[] embed(Document document) {
                throw new UnsupportedOperationException("the gateway embeds through call()");
            }
        };
    }

    /**
     * A stubbed model configured as {@code llama3.2}, with plain options that can't hold a schema. It records the
     * prompt, takes 1.5 seconds of test time, then returns or throws whatever {@code answer} does.
     */
    private ChatModel modelAnswering(Supplier<ChatResponse> answer) {
        return modelAnswering(answer, ChatOptions.builder().model("llama3.2").build());
    }

    private ChatModel modelAnswering(Supplier<ChatResponse> answer, ChatOptions defaults) {
        return new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                prompts.add(prompt);
                clock.advance(Duration.ofMillis(1500));
                return answer.get();
            }

            @Override
            public ChatOptions getDefaultOptions() {
                return defaults;
            }
        };
    }

    /** What Ollama returns: the answer, the exact model tag and the token counts. */
    private static ChatResponse pong(int inputTokens, int outputTokens) {
        return new ChatResponse(
                List.of(new Generation(new AssistantMessage("pong"))),
                ChatResponseMetadata.builder()
                        .model("llama3.2:latest")
                        .usage(new DefaultUsage(inputTokens, outputTokens))
                        .build());
    }

    private record LoggedCall(
            String purpose,
            String provider,
            String model,
            String promptVersion,
            int inputTokens,
            int outputTokens,
            BigDecimal costUsd,
            long latencyMs,
            String status,
            String error,
            Instant createdAt) {}

    private LoggedCall loggedCall(long id) {
        return jdbc.sql("SELECT * FROM llm_call WHERE id = :id")
                .param("id", id)
                .query((rs, row) -> new LoggedCall(
                        rs.getString("purpose"),
                        rs.getString("provider"),
                        rs.getString("model"),
                        rs.getString("prompt_version"),
                        rs.getInt("input_tokens"),
                        rs.getInt("output_tokens"),
                        rs.getBigDecimal("cost_usd"),
                        rs.getLong("latency_ms"),
                        rs.getString("status"),
                        rs.getString("error"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .single();
    }

    /** A clock that only moves when a test moves it, so latencies are exact. */
    private static final class TestClock extends Clock {

        private Instant now;

        TestClock(Instant start) {
            this.now = start;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }
    }
}
