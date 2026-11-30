package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.triage.TriageResult;

/** What {@link TriageAnswerParser} made of one answer: a checked result, or why it was rejected. */
sealed interface ParsedAnswer {

    record Parsed(TriageResult result) implements ParsedAnswer {}

    /** @param error what is wrong, in words the retry prompt can show the model */
    record Rejected(String error) implements ParsedAnswer {}
}
