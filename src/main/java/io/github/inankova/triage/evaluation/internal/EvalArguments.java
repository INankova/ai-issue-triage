package io.github.inankova.triage.evaluation.internal;

import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.ApplicationArguments;

/**
 * The options of the eval command: {@code --eval.dataset=classification-v1-dev} and {@code --eval.classifier=b1},
 * both required.
 *
 * @param dataset the dataset name, as written in reports and the experiment log
 * @param version the dataset version folder, for example {@code v1}
 * @param split {@code dev} or {@code test}
 * @param classifier the classifier name, for example {@code b0}
 */
record EvalArguments(String dataset, String version, String split, String classifier) {

    /** Only dev and test are measured; the train pool is for few-shot examples and kNN (EVALUATION §2.2). */
    private static final Pattern DATASET = Pattern.compile("classification-(v\\d+)-(dev|test)");

    static EvalArguments from(ApplicationArguments arguments) {
        String dataset = required(arguments, "eval.dataset", "classification-v1-dev");
        String classifier = required(arguments, "eval.classifier", "b0");
        Matcher name = DATASET.matcher(dataset);
        if (!name.matches()) {
            throw new IllegalArgumentException("--eval.dataset must look like classification-<version>-<dev|test>, "
                    + "for example classification-v1-dev; got: " + dataset);
        }
        return new EvalArguments(dataset, name.group(1), name.group(2), classifier);
    }

    /** The split file to measure, for example {@code <root>/v1/dev.csv}. */
    Path datasetFile(Path root) {
        return root.resolve(version).resolve(split + ".csv");
    }

    /** The train pool of the same version, which the baselines learn from. */
    Path trainFile(Path root) {
        return root.resolve(version).resolve("train.csv");
    }

    /** The last value given for {@code --name}. */
    private static String required(ApplicationArguments arguments, String name, String example) {
        List<String> values = arguments.getOptionValues(name);
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("--" + name + " is required, for example --" + name + "=" + example);
        }
        return values.getLast();
    }
}
