package io.github.inankova.triage.evaluation.internal;

import io.github.inankova.triage.evaluation.EvalRun;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the headline numbers of an eval run from its {@code report.json} (ROADMAP P4.4). It reads the JSON as a tree
 * instead of mapping it to {@code EvalReport}, because older reports lack fields added later: {@code invalid} and
 * {@code callFailed} (P3.6) and the model in {@code usage} (P3.7). A missing count reads as 0, a missing model as
 * {@code null}.
 */
final class ReportJson {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ReportJson() {}

    static EvalRun read(Path reportJson) throws IOException {
        return parse(Files.readString(reportJson));
    }

    static EvalRun parse(String json) {
        JsonNode report = JSON.readTree(json);
        JsonNode metrics = report.path("metrics");
        JsonNode usage = report.path("usage"); // missing for a baseline in older reports, null in newer ones
        boolean calledAModel = !usage.isMissingNode() && !usage.isNull();
        String model = calledAModel ? usage.path("models").asString("") : "";
        return new EvalRun(
                report.path("dataset").asString(),
                report.path("classifier").asString(),
                model.isEmpty() ? null : model,
                metrics.path("total").asInt(),
                metrics.path("macroF1").asDouble(),
                metrics.path("accuracy").asDouble(),
                report.path("coverageAt95").asDouble(),
                report.path("invalid").asInt(0),
                report.path("callFailed").asInt(0),
                calledAModel ? usage.path("costUsd").decimalValue() : null,
                Instant.parse(report.path("startedAt").asString()));
    }
}
