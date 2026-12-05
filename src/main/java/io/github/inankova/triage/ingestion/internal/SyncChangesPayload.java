package io.github.inankova.triage.ingestion.internal;

import tools.jackson.databind.json.JsonMapper;

/** The JSON payload of a SYNC_CHANGES job, such as {@code {"repo":"owner/name"}} (P6.6). */
record SyncChangesPayload(String repo) {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    String toJson() {
        return JSON.writeValueAsString(this);
    }

    static SyncChangesPayload fromJson(String json) {
        return JSON.readValue(json, SyncChangesPayload.class);
    }
}
