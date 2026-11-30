package io.github.inankova.triage.llm.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.llm.LlmException;
import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.llm.LlmResponse;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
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
import org.springframework.ai.model.tool.StructuredOutputChatOptions;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The gateway with a stubbed {@link ChatModel}, so no real model is called (CLAUDE.md), and the real {@code llm_call}
 * table, so the logged row is checked as stored (ROADMAP P3.1).
 */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class SpringAiLlmGatewayTests {

    private static final Instant NOW = Instant.parse("2026-11-30T09:00:00Z");

    /** Local models are free. */
    private static final LlmProperties LOCAL = new LlmProperties("ollama", BigDecimal.ZERO, BigDecimal.ZERO, null);

    private static final LlmRequest REQUEST =
            new LlmRequest("smoke", "v1", "You answer with one word.", "Reply with the word pong.");

    private static final String SCHEMA = """
            {"type": "object", "properties": {"answer": {"type": "string"}}, "required": ["answer"]}""";

    private final JdbcClient jdbc;

    private final TestClock clock = new TestClock(NOW);

    /** Every prompt the stubbed model received. */
    private final List<Prompt> prompts = new ArrayList<>();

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
        LlmProperties hosted = new LlmProperties("anthropic", new BigDecimal("2"), new BigDecimal("10"), null);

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
    void sendsTheRequestWithoutTheSchemaWhenTheProviderCannotEnforceIt() {
        gateway(modelAnswering(() -> pong(10, 1)), LOCAL).chat(REQUEST.withOutputSchema(SCHEMA));

        assertThat(prompts.getFirst().getOptions() instanceof StructuredOutputChatOptions)
                .isFalse();
        assertThat(prompts.getFirst().getUserMessage().getText()).isEqualTo("Reply with the word pong.");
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

    private SpringAiLlmGateway gateway(ChatModel model, LlmProperties properties) {
        return new SpringAiLlmGateway(model, new LlmCallLog(jdbc), properties, clock);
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
