package io.github.inankova.triage.issues;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The JSON payload of the pipeline's jobs, which are all about one issue (ROADMAP P6.3). */
class IssueJobPayloadTests {

    @Test
    void writesTheIssueIdAsJson() {
        assertThat(new IssueJobPayload(42).toJson()).isEqualTo("{\"issueId\":42}");
    }

    @Test
    void readsItBackAsPostgresReturnsIt() {
        // jsonb gives its own spacing back, so the payload a worker reads isn't the exact text that was stored.
        assertThat(IssueJobPayload.fromJson("{\"issueId\": 42}")).isEqualTo(new IssueJobPayload(42));
    }
}
