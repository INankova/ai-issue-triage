package io.github.inankova.triage.evaluation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

/** The options of the eval command (EVALUATION §7, ROADMAP P2.6). */
class EvalArgumentsTests {

    @Test
    void readsTheDatasetAndTheClassifier() {
        EvalArguments arguments = parse("--eval.dataset=classification-v1-dev", "--eval.classifier=b1");

        assertThat(arguments.dataset()).isEqualTo("classification-v1-dev");
        assertThat(arguments.classifier()).isEqualTo("b1");
        assertThat(arguments.datasetFile(Path.of("eval"))).isEqualTo(Path.of("eval", "v1", "dev.csv"));
        assertThat(arguments.trainFile(Path.of("eval"))).isEqualTo(Path.of("eval", "v1", "train.csv"));
    }

    @Test
    void acceptsTheTestSplit() {
        EvalArguments arguments = parse("--eval.dataset=classification-v1-test", "--eval.classifier=b0");

        assertThat(arguments.datasetFile(Path.of("eval"))).isEqualTo(Path.of("eval", "v1", "test.csv"));
    }

    @Test
    void needsBothOptions() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> parse("--eval.classifier=b0"))
                .withMessageContaining("--eval.dataset");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> parse("--eval.dataset=classification-v1-dev"))
                .withMessageContaining("--eval.classifier");
    }

    @Test
    void refusesADatasetNameItDoesNotKnow() {
        // The train pool is for few-shot examples and kNN, not for measuring.
        assertThatIllegalArgumentException()
                .isThrownBy(() -> parse("--eval.dataset=classification-v1-train", "--eval.classifier=b0"))
                .withMessageContaining("classification-<version>-<dev|test>");
    }

    private static EvalArguments parse(String... args) {
        return EvalArguments.from(new DefaultApplicationArguments(args));
    }
}
