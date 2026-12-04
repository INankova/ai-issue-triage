package io.github.inankova.triage.issues;

import tools.jackson.databind.json.JsonMapper;

/**
 * The JSON payload of a job about one issue, such as {@code {"issueId":42}} (ROADMAP P6.3). It holds the id only: the
 * handler reads the issue's current text when it runs, so a job never works on a stale copy.
 */
public record IssueJobPayload(long issueId) {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    public String toJson() {
        return JSON.writeValueAsString(this);
    }

    public static IssueJobPayload fromJson(String json) {
        return JSON.readValue(json, IssueJobPayload.class);
    }
}
