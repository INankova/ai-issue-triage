package io.github.inankova.triage.evaluation;

/**
 * What a classifier sees of an issue: the title and the body, nothing else. Labels, comments and closing information
 * would give the answer away (EVALUATION §5).
 *
 * @param body the issue body; an issue without one gets an empty string, so classifiers never see {@code null}
 */
public record IssueText(String title, String body) {

    public IssueText {
        body = body == null ? "" : body;
    }
}
