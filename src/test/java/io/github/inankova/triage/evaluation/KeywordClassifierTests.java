package io.github.inankova.triage.evaluation;

import static io.github.inankova.triage.issues.Category.BUG;
import static io.github.inankova.triage.issues.Category.DOCUMENTATION;
import static io.github.inankova.triage.issues.Category.ENHANCEMENT;
import static io.github.inankova.triage.issues.Category.INVALID;
import static io.github.inankova.triage.issues.Category.QUESTION;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** B1, the keyword-rules baseline (EVALUATION §4, ROADMAP P2.6). */
class KeywordClassifierTests {

    private final KeywordClassifier b1 = new KeywordClassifier(INVALID);

    @Test
    void findsEachCategoryByItsKeywordsInTheTitle() {
        assertThat(classify("How do I set the port?", "")).isEqualTo(new Prediction(QUESTION, 0.7));
        assertThat(classify("Is there a way to disable the banner", "")).isEqualTo(new Prediction(QUESTION, 0.7));
        assertThat(classify("Typo in the reference guide", "")).isEqualTo(new Prediction(DOCUMENTATION, 0.7));
        assertThat(classify("Document the server.port property", "")).isEqualTo(new Prediction(DOCUMENTATION, 0.7));
        assertThat(classify("NullPointerException on startup", "")).isEqualTo(new Prediction(BUG, 0.7));
        assertThat(classify("Add support for Kotlin 2.2", "")).isEqualTo(new Prediction(ENHANCEMENT, 0.7));
    }

    @Test
    void looksAtTheBodyWithLessConfidenceWhenTheTitleSaysNothing() {
        assertThat(classify("Startup is slow", "Stack trace:\n  at com.example.App.main"))
                .isEqualTo(new Prediction(BUG, 0.5));
    }

    @Test
    void trustsTheTitleOverTheBody() {
        assertThat(classify("Clarify the documentation of server.port", "It throws an IllegalStateException"))
                .isEqualTo(new Prediction(DOCUMENTATION, 0.7));
    }

    @Test
    void checksQuestionBeforeTheOtherCategories() {
        assertThat(classify("How can I avoid this exception?", "")).isEqualTo(new Prediction(QUESTION, 0.7));
    }

    @Test
    void ignoresTheIssueTemplateInHtmlComments() {
        String body = "<!-- Please ask questions on Stack Overflow, not here: how do I ... -->\nThe app starts slowly";

        assertThat(classify("Odd behaviour", body)).isEqualTo(new Prediction(INVALID, 0.3));
    }

    @Test
    void fallsBackWithLowConfidenceWhenNoKeywordMatches() {
        assertThat(classify("Odd behaviour", "")).isEqualTo(new Prediction(INVALID, 0.3));
        assertThat(classify("Odd behaviour", null)).isEqualTo(new Prediction(INVALID, 0.3));
    }

    private Prediction classify(String title, String body) {
        return b1.classify(new IssueText(title, body));
    }
}
