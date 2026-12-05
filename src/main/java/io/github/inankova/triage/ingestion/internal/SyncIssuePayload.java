package io.github.inankova.triage.ingestion.internal;

import tools.jackson.databind.json.JsonMapper;

/**
 * The JSON payload of a SYNC_ISSUE job, such as {@code {"repo":"owner/name","number":7}} (P6.4). It names the issue
 * by repository and number, as GitHub does: the issue may not be stored yet, so it has no id of ours.
 */
record SyncIssuePayload(String repo, int number) {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    String toJson() {
        return JSON.writeValueAsString(this);
    }

    static SyncIssuePayload fromJson(String json) {
        return JSON.readValue(json, SyncIssuePayload.class);
    }
}
