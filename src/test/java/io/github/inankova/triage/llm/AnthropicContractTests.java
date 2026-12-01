package io.github.inankova.triage.llm;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.not;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static io.github.inankova.triage.issues.Category.BUG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import com.github.tomakehurst.wiremock.matching.StringValuePattern;
import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.triage.TriageClassifier;
import io.github.inankova.triage.triage.TriageOutcome;
import io.github.inankova.triage.triage.TriageOutcome.Valid;
import java.math.BigDecimal;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Contract tests for the hosted provider behind the {@code cloud} profile (ROADMAP P3.9). A WireMock server stands in
 * for Anthropic's Messages API, so the whole path runs (prompt, gateway, Spring AI, the official Anthropic SDK, HTTP)
 * with a made-up key and no network access. The stubbed responses follow Anthropic's documented formats.
 */
@SpringBootTest
@ActiveProfiles("cloud")
@Import(TestcontainersConfiguration.class)
class AnthropicContractTests {

    private static final WireMockServer anthropic =
            new WireMockServer(wireMockConfig().dynamicPort());

    static {
        anthropic.start(); // before the Spring context reads its URL below
    }

    @DynamicPropertySource
    static void pointTheProviderAtWireMock(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.anthropic.base-url", anthropic::baseUrl);
        registry.add("spring.ai.anthropic.api-key", () -> "sk-ant-api03-test-key"); // made up, in the real format
    }

    @AfterAll
    static void stopWireMock() {
        anthropic.stop();
    }

    /** What the Messages API returns: a thinking block (Claude Opus 5.5 always thinks), then the JSON answer. */
    private static final String ANSWER = """
            {
              "id": "msg_test_01",
              "type": "message",
              "role": "assistant",
              "model": "claude-opus-5-5",
              "content": [
                {"type": "thinking", "thinking": "", "signature": "test-signature"},
                {"type": "text", "text": "{\\"category\\": \\"BUG\\", \\"regression\\": true, \\"confidence\\": 0.9, \\"rationale\\": \\"Startup fails after an upgrade.\\"}"}
              ],
              "stop_reason": "end_turn",
              "stop_sequence": null,
              "usage": {"input_tokens": 1500, "output_tokens": 200}
            }""";

    private final TriageClassifier classifier;

    private final LlmGateway gateway;

    private final ChatModel chatModel;

    private final JdbcClient jdbc;

    AnthropicContractTests(
            @Autowired TriageClassifier classifier,
            @Autowired LlmGateway gateway,
            @Autowired ChatModel chatModel,
            @Autowired JdbcClient jdbc) {
        this.classifier = classifier;
        this.gateway = gateway;
        this.chatModel = chatModel;
        this.jdbc = jdbc;
    }

    @BeforeEach
    void resetTheStub() {
        anthropic.resetAll();
    }

    @Test
    void usesAnthropicInsteadOfOllama() {
        assertThat(chatModel).isInstanceOf(AnthropicChatModel.class);
    }

    @Test
    void sendsTheTriageRequestInAnthropicsFormat() {
        anthropic.stubFor(post(urlEqualTo("/v1/messages")).willReturn(json(200, ANSWER)));

        classifier.classify("Startup fails after upgrade", "After upgrading to 3.5.0 the app no longer starts.");

        anthropic.verify(1, postRequestedFor(urlEqualTo("/v1/messages")));
        // Spring AI 2.1 hands the key to the official Anthropic Java SDK (3.8), which sends it as a Bearer token.
        // Anthropic's own cURL examples show it in x-api-key instead; the first real call (S9) confirms the API
        // accepts the SDK's form. If the SDK changes, this check says so.
        verifyRequest(postRequestedFor(urlEqualTo("/v1/messages"))
                .withHeader("Authorization", equalTo("Bearer sk-ant-api03-test-key")));
        verifyRequest(
                postRequestedFor(urlEqualTo("/v1/messages")).withHeader("anthropic-version", equalTo("2026-10-21")));
        verifyRequest(body(matchingJsonPath("$.model", equalTo("claude-opus-5-5"))));
        verifyRequest(body(matchingJsonPath("$.max_tokens", equalTo("4096"))));
        verifyRequest(body(matchingJsonPath("$.system", containing("You are a maintainer of Spring Boot"))));
        verifyRequest(body(matchingJsonPath("$.messages[0].role", equalTo("user"))));
        verifyRequest(body(
                matchingJsonPath("$.messages[0].content", containing("<title>Startup fails after upgrade</title>"))));
        // The answer's JSON Schema goes along as structured output.
        verifyRequest(body(matchingJsonPath("$.output_config.format.type", equalTo("json_schema"))));
        verifyRequest(body(matchingJsonPath("$.output_config.format.schema.properties.category.enum")));
        // Claude Opus 5.5 rejects sampling parameters, so none are sent.
        verifyRequest(body(not(matchingJsonPath("$.temperature"))));
    }

    /** One check per call, so a failure names exactly the part of the request that differs. */
    private static void verifyRequest(RequestPatternBuilder pattern) {
        anthropic.verify(1, pattern);
    }

    private static RequestPatternBuilder body(StringValuePattern pattern) {
        return postRequestedFor(urlEqualTo("/v1/messages")).withRequestBody(pattern);
    }

    @Test
    void readsTheStructuredAnswerAndLogsItsTokensAndCost() {
        anthropic.stubFor(post(urlEqualTo("/v1/messages")).willReturn(json(200, ANSWER)));

        TriageOutcome outcome = classifier.classify("Startup fails after upgrade", "The app no longer starts.");

        assertThat(outcome).isInstanceOfSatisfying(Valid.class, valid -> {
            assertThat(valid.result().category()).isEqualTo(BUG);
            assertThat(valid.result().confidence()).isEqualTo(0.9);
            assertThat(valid.attempts()).isEqualTo(1);
            assertThat(valid.model()).isEqualTo("claude-opus-5-5");
        });
        LoggedCall call = loggedCall(outcome.callId());
        assertThat(call.provider()).isEqualTo("anthropic");
        assertThat(call.inputTokens()).isEqualTo(1500);
        assertThat(call.outputTokens()).isEqualTo(200);
        // 1,500 × $4 / 1M + 200 × $20 / 1M = $0.006 + $0.004
        assertThat(call.costUsd()).isEqualByComparingTo("0.010");
    }

    @Test
    void reportsARateLimitAsAFailedCallWithoutRetrying() {
        anthropic.stubFor(
                post(urlEqualTo("/v1/messages")).willReturn(json(429, """
                                {"type": "error", "error": {"type": "rate_limit_error",
                                 "message": "Number of request tokens has exceeded your per-minute rate limit"}}""").withHeader("retry-after", "30")));

        LlmException failure = catchThrowableOfType(LlmException.class, () -> gateway.chat(request()));

        assertThat(failure).hasMessageContaining("429");
        assertThat(loggedCall(failure.callId()).status()).isEqualTo("ERROR");
        anthropic.verify(1, postRequestedFor(urlEqualTo("/v1/messages"))); // the gateway decides about retries
    }

    @Test
    void reportsAnOverloadedProviderAsAFailedCall() {
        anthropic.stubFor(post(urlEqualTo("/v1/messages")).willReturn(json(529, """
                        {"type": "error", "error": {"type": "overloaded_error", "message": "Overloaded"}}""")));

        LlmException failure = catchThrowableOfType(LlmException.class, () -> gateway.chat(request()));

        assertThat(failure).hasMessageContaining("529");
        assertThat(loggedCall(failure.callId()).error()).contains("529");
        anthropic.verify(1, postRequestedFor(urlEqualTo("/v1/messages")));
    }

    private static LlmRequest request() {
        return new LlmRequest("smoke", null, "You answer with one word.", "Reply with the word pong.");
    }

    private static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder json(int status, String body) {
        return aResponse()
                .withStatus(status)
                .withHeader("Content-Type", "application/json")
                .withBody(body);
    }

    private record LoggedCall(
            String provider, int inputTokens, int outputTokens, BigDecimal costUsd, String status, String error) {}

    private LoggedCall loggedCall(long id) {
        return jdbc.sql("SELECT * FROM llm_call WHERE id = :id")
                .param("id", id)
                .query((rs, row) -> new LoggedCall(
                        rs.getString("provider"),
                        rs.getInt("input_tokens"),
                        rs.getInt("output_tokens"),
                        rs.getBigDecimal("cost_usd"),
                        rs.getString("status"),
                        rs.getString("error")))
                .single();
    }
}
