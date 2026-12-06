package io.github.inankova.triage.llm.internal;

import io.github.inankova.triage.llm.LlmBudgetExceededException;
import io.github.inankova.triage.llm.LlmEmbeddings;
import io.github.inankova.triage.llm.LlmException;
import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.llm.LlmRequest;
import io.github.inankova.triage.llm.LlmResponse;
import io.github.inankova.triage.llm.internal.LlmCallLog.LlmCall;
import io.github.inankova.triage.llm.internal.LlmCallLog.Status;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.embedding.EmbeddingResponseMetadata;
import org.springframework.ai.model.tool.StructuredOutputChatOptions;
import org.springframework.stereotype.Component;

/**
 * The {@link LlmGateway} on top of Spring AI's {@link ChatModel} and {@link EmbeddingModel}, which Spring Boot
 * auto-configures for the active provider (Ollama chat and in-process ONNX embeddings on the {@code local} profile).
 * The {@code demo} profile has neither model, so every call fails before it starts (P8.4). Before a call it checks the daily budget, and for a chat call asks the circuit breaker and the rate limiter
 * ({@link LlmResilience}); after it, it reads the token counts the provider reports, prices them, logs the call and
 * counts tokens and cost in metrics, then returns the answer or throws.
 */
@Component
class SpringAiLlmGateway implements LlmGateway {

    private static final Logger log = LoggerFactory.getLogger(SpringAiLlmGateway.class);

    /** Long provider error messages are cut, so one failure can't fill the table. */
    private static final int MAX_ERROR_LENGTH = 1000;

    /** Empty when {@code spring.ai.model.chat} is {@code none}, as in the demo (P8.4): then {@link #chat} fails. */
    private final Optional<ChatModel> chatModel;

    /** Empty when {@code spring.ai.model.embedding} is {@code none}, as in tests: then only {@link #embed} fails. */
    private final Optional<EmbeddingModel> embeddingModel;

    private final LlmCallLog callLog;

    private final LlmProperties properties;

    private final EmbeddingProperties embedding;

    private final Clock clock;

    private final MeterRegistry meters;

    private final LlmResilience resilience;

    SpringAiLlmGateway(
            Optional<ChatModel> chatModel,
            Optional<EmbeddingModel> embeddingModel,
            LlmCallLog callLog,
            LlmProperties properties,
            EmbeddingProperties embedding,
            Clock clock,
            MeterRegistry meters,
            LlmResilience resilience) {
        this.chatModel = chatModel;
        this.embeddingModel = embeddingModel;
        this.callLog = callLog;
        this.properties = properties;
        this.embedding = embedding;
        this.clock = clock;
        this.meters = meters;
        this.resilience = resilience;
    }

    @Override
    public LlmEmbeddings embed(String purpose, List<String> texts) {
        EmbeddingModel model = embeddingModel.orElseThrow(() -> new IllegalStateException(
                "No embedding model is configured: set spring.ai.model.embedding, for example to transformers"));
        checkDailyBudget();
        Instant start = clock.instant();
        EmbeddingResponse response;
        try {
            response = model.call(new EmbeddingRequest(texts, null)); // null: the model's configured options
        } catch (RuntimeException e) {
            String error = errorText(e);
            long callId = callLog.save(new LlmCall(
                    purpose,
                    embedding.provider(),
                    embedding.model(),
                    null,
                    0,
                    0,
                    BigDecimal.ZERO,
                    millisSince(start),
                    Status.ERROR,
                    error,
                    start));
            throw new LlmException("Embedding call #" + callId + " failed: " + error, callId, e);
        }
        long latencyMs = millisSince(start);

        EmbeddingResponseMetadata metadata = response.getMetadata();
        Usage usage = metadata.getUsage();
        int inputTokens = usage == null ? 0 : orZero(usage.getPromptTokens());
        String modelName = isBlank(metadata.getModel()) ? embedding.model() : metadata.getModel();
        long callId = callLog.save(new LlmCall(
                purpose,
                embedding.provider(),
                modelName,
                null,
                inputTokens,
                0,
                BigDecimal.ZERO,
                latencyMs,
                Status.OK,
                null,
                start));
        recordMetrics(purpose, modelName, inputTokens, 0, BigDecimal.ZERO);
        List<float[]> vectors =
                response.getResults().stream().map(Embedding::getOutput).toList();
        return new LlmEmbeddings(callId, vectors, modelName, inputTokens, Duration.ofMillis(latencyMs));
    }

    @Override
    public LlmResponse chat(LlmRequest request) {
        ChatModel model = chatModel.orElseThrow(() -> new IllegalStateException(
                "No chat model is configured: set spring.ai.model.chat, for example to ollama"));
        checkDailyBudget();
        resilience.acquirePermission(); // a refused call is never sent, so there is nothing to log
        Instant start = clock.instant();
        ChatResponse response;
        try {
            response = model.call(prompt(model, request));
        } catch (RuntimeException e) {
            long latencyMs = millisSince(start);
            resilience.onError(latencyMs, e);
            String error = errorText(e);
            long callId = callLog.save(new LlmCall(
                    request.purpose(),
                    properties.provider(),
                    requestedModel(model, request),
                    request.promptVersion(),
                    0,
                    0,
                    BigDecimal.ZERO,
                    latencyMs,
                    Status.ERROR,
                    error,
                    start));
            throw new LlmException("LLM call #" + callId + " failed: " + error, callId, e);
        }
        long latencyMs = millisSince(start);
        resilience.onSuccess(latencyMs);

        ChatResponseMetadata metadata = response.getMetadata();
        Usage usage = metadata.getUsage();
        int inputTokens = orZero(usage.getPromptTokens());
        int outputTokens = orZero(usage.getCompletionTokens());
        String answeredBy = isBlank(metadata.getModel()) ? requestedModel(model, request) : metadata.getModel();
        BigDecimal cost = properties.cost(inputTokens, outputTokens);
        long callId = callLog.save(new LlmCall(
                request.purpose(),
                properties.provider(),
                answeredBy,
                request.promptVersion(),
                inputTokens,
                outputTokens,
                cost,
                latencyMs,
                Status.OK,
                null,
                start));
        recordMetrics(request.purpose(), answeredBy, inputTokens, outputTokens, cost);
        log.debug(
                "LLM call #{}: {} tokens in, {} out, {} ms on {}",
                callId,
                inputTokens,
                outputTokens,
                latencyMs,
                answeredBy);
        return new LlmResponse(
                callId, text(response), answeredBy, inputTokens, outputTokens, cost, Duration.ofMillis(latencyMs));
    }

    /**
     * Refuses the call when the calls of the current UTC day have already cost the daily budget (P3.8). It checks what
     * was spent before this call, so parallel calls can overshoot the budget by the few calls already under way.
     */
    private void checkDailyBudget() {
        BigDecimal budget = properties.dailyBudgetUsd();
        if (budget == null) {
            return;
        }
        Instant startOfDay = clock.instant().truncatedTo(ChronoUnit.DAYS); // midnight UTC
        BigDecimal spentToday = callLog.costSince(startOfDay);
        if (spentToday.compareTo(budget) >= 0) {
            throw new LlmBudgetExceededException(spentToday, budget);
        }
    }

    /** {@code llm.tokens} and {@code llm.cost.usd} (DESIGN §15), next to the observations Spring AI emits itself. */
    private void recordMetrics(String purpose, String model, int inputTokens, int outputTokens, BigDecimal cost) {
        Counter.builder("llm.tokens")
                .description("Tokens sent to and received from language models")
                .tags("model", model, "purpose", purpose, "type", "input")
                .register(meters)
                .increment(inputTokens);
        Counter.builder("llm.tokens")
                .description("Tokens sent to and received from language models")
                .tags("model", model, "purpose", purpose, "type", "output")
                .register(meters)
                .increment(outputTokens);
        Counter.builder("llm.cost.usd")
                .description("What language model calls cost, in US dollars")
                .tags("model", model, "purpose", purpose)
                .register(meters)
                .increment(cost.doubleValue());
    }

    private static Prompt prompt(ChatModel chatModel, LlmRequest request) {
        List<Message> messages = new ArrayList<>();
        if (!request.system().isEmpty()) {
            messages.add(new SystemMessage(request.system()));
        }
        messages.add(new UserMessage(request.user()));
        ChatOptions options = options(chatModel, request);
        return options == null ? new Prompt(messages) : new Prompt(messages, options);
    }

    /**
     * The provider's own options with the request's model and JSON Schema, or {@code null} when the request asks for
     * neither. Starting from the default options keeps the configured temperature and the rest. Spring AI's
     * {@link StructuredOutputChatOptions} is the provider-neutral way to set the schema (Ollama turns it into its
     * {@code format} field); a provider that can't enforce one gets none, and the prompt and the parser still ask for
     * and check the shape.
     */
    private static ChatOptions options(ChatModel chatModel, LlmRequest request) {
        String schema = request.outputSchema();
        String model = request.model();
        ChatOptions defaults = chatModel.getDefaultOptions();
        boolean enforcesSchema =
                schema != null && defaults != null && defaults.mutate() instanceof StructuredOutputChatOptions.Builder;
        if (model == null && !enforcesSchema) {
            return null;
        }
        ChatOptions.Builder<?> builder = defaults == null ? ChatOptions.builder() : defaults.mutate();
        if (model != null) {
            builder.model(model);
        }
        if (enforcesSchema) {
            ((StructuredOutputChatOptions.Builder<?>) builder).outputSchema(schema);
        }
        return builder.build();
    }

    private long millisSince(Instant start) {
        return Duration.between(start, clock.instant()).toMillis();
    }

    /** The model the request asked for, for when the response doesn't name one (or there is no response). */
    private static String requestedModel(ChatModel chatModel, LlmRequest request) {
        return request.model() != null ? request.model() : configuredModel(chatModel);
    }

    /** The model set in the configuration. */
    private static String configuredModel(ChatModel chatModel) {
        ChatOptions options = chatModel.getDefaultOptions();
        return options == null || isBlank(options.getModel()) ? "unknown" : options.getModel();
    }

    private static String text(ChatResponse response) {
        Generation result = response.getResult();
        String text = result == null ? null : result.getOutput().getText();
        return text == null ? "" : text;
    }

    /** For example "IllegalStateException: I/O error: Connection refused". */
    private static String errorText(RuntimeException e) {
        String text = e.getClass().getSimpleName() + ": " + e.getMessage();
        return text.length() <= MAX_ERROR_LENGTH ? text : text.substring(0, MAX_ERROR_LENGTH);
    }

    private static int orZero(Integer tokens) {
        return tokens == null ? 0 : tokens;
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
