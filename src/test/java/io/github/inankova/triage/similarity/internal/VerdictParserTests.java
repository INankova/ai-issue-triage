package io.github.inankova.triage.similarity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.similarity.DuplicateVerdict;
import io.github.inankova.triage.similarity.internal.VerdictParser.Invalid;
import io.github.inankova.triage.similarity.internal.VerdictParser.Valid;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Reading and checking the judge's answer: model output is untrusted, too (CLAUDE.md, ROADMAP P5.5). */
class VerdictParserTests {

    private static final Set<Integer> CANDIDATES = Set.of(101, 102, 103);

    @Test
    void readsADuplicateOfOneOfTheCandidates() {
        assertThat(VerdictParser.parse(
                        "{\"duplicateOf\": 102, \"confidence\": 0.8, \"rationale\": \"Same exception.\"}", CANDIDATES))
                .isEqualTo(new Valid(new DuplicateVerdict(102, 0.8, "Same exception.")));
    }

    @Test
    void readsNotADuplicate() {
        assertThat(VerdictParser.parse(
                        "{\"duplicateOf\": null, \"confidence\": 0.9, \"rationale\": \"Different problem.\"}",
                        CANDIDATES))
                .isEqualTo(new Valid(new DuplicateVerdict(null, 0.9, "Different problem.")));
    }

    @Test
    void findsTheObjectInsideOtherText() {
        assertThat(VerdictParser.parse(
                        "Sure! {\"duplicateOf\": 101, \"confidence\": 1, \"rationale\": \"Same.\"} Done.", CANDIDATES))
                .isInstanceOf(Valid.class);
    }

    @Test
    void refusesANumberThatWasNotACandidate() {
        // The judge may only pick an issue it was shown; anything else is made up.
        assertThat(error("{\"duplicateOf\": 7, \"confidence\": 0.8, \"rationale\": \"Same.\"}"))
                .contains("7")
                .contains("not one of the candidates");
    }

    @Test
    void refusesMissingOrBrokenFields() {
        assertThat(error("{\"duplicateOf\": null, \"rationale\": \"x\"}")).contains("confidence");
        assertThat(error("{\"duplicateOf\": null, \"confidence\": 1.5, \"rationale\": \"x\"}"))
                .contains("confidence");
        assertThat(error("{\"duplicateOf\": null, \"confidence\": 0.5, \"rationale\": \" \"}"))
                .contains("rationale");
        assertThat(error("{\"duplicateOf\": \"101\", \"confidence\": 0.5, \"rationale\": \"x\"}"))
                .contains("duplicateOf");
        assertThat(error("{\"confidence\": 0.5, \"rationale\": \"x\"}")).contains("duplicateOf");
    }

    @Test
    void refusesAnAnswerWithoutJson() {
        assertThat(error("I think it is #101.")).contains("no JSON object");
        assertThat(error("{\"duplicateOf\": 101,")).contains("no JSON object");
    }

    private static String error(String answer) {
        return ((Invalid) VerdictParser.parse(answer, CANDIDATES)).error();
    }
}
