package io.github.inankova.triage.similarity;

/**
 * The duplicate judge's answer, checked (ROADMAP P5.5).
 *
 * @param duplicateOf the number of the earlier issue the new one duplicates, always one of the candidates; {@code null}
 *     when it duplicates none of them
 * @param confidence from 0 to 1, as the model gives it; not calibrated
 * @param rationale one sentence from the model; untrusted text, so a page must escape it
 */
public record DuplicateVerdict(Integer duplicateOf, double confidence, String rationale) {}
