package io.github.inankova.triage.evaluation.internal;

import io.github.inankova.triage.issues.Category;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.ApplicationArguments;

/**
 * The options of the eval command: {@code --eval.dataset=classification-v1-dev} and {@code --eval.classifier=b1},
 * both required. A size at the end of the dataset name, as in {@code classification-v1-dev-50}, measures a fixed
 * subset with the same number of issues per category: fast enough to iterate on a prompt with a local model (P3.6).
 *
 * @param dataset the dataset name, as written in reports and the experiment log
 * @param version the dataset version folder, for example {@code v1}
 * @param split {@code dev} or {@code test}
 * @param perCategory how many issues of each category the subset takes, or {@code null} for the whole split
 * @param classifier the classifier name, for example {@code b0}
 * @param examples how many few-shot examples from the train pool the LLM gets per issue ({@code --eval.examples}, P5.6);
 *     0 for none
 * @param fetchMissing whether dataset issues that aren't stored are first fetched from GitHub
 *     ({@code --eval.fetch-missing}, P8.5); without it a missing issue stops the run
 */
record EvalArguments(
        String dataset,
        String version,
        String split,
        Integer perCategory,
        String classifier,
        int examples,
        boolean fetchMissing) {

    /** Only dev and test are measured; the train pool is for few-shot examples and kNN (EVALUATION §2.2). */
    private static final Pattern DATASET = Pattern.compile("classification-(v\\d+)-(dev|test)(?:-(\\d+))?");

    private static final int CATEGORIES = Category.values().length;

    static EvalArguments from(ApplicationArguments arguments) {
        String dataset = required(arguments, "eval.dataset", "classification-v1-dev");
        String classifier = required(arguments, "eval.classifier", "b0");
        Matcher name = DATASET.matcher(dataset);
        if (!name.matches()) {
            throw new IllegalArgumentException("--eval.dataset must look like classification-<version>-<dev|test>"
                    + "[-<size>], for example classification-v1-dev or classification-v1-dev-50; got: " + dataset);
        }
        Integer perCategory = null;
        if (name.group(3) != null) {
            int size = Integer.parseInt(name.group(3));
            if (size == 0 || size % CATEGORIES != 0) {
                throw new IllegalArgumentException("The subset size must be a multiple of " + CATEGORIES
                        + ", the number of categories; got: " + size);
            }
            perCategory = size / CATEGORIES;
        }
        List<String> exampleValues = arguments.getOptionValues("eval.examples");
        int examples = exampleValues == null || exampleValues.isEmpty() ? 0 : Integer.parseInt(exampleValues.getLast());
        if (examples < 0) {
            throw new IllegalArgumentException("--eval.examples must be 0 or more; got: " + examples);
        }
        boolean fetchMissing = arguments.containsOption("eval.fetch-missing"); // a flag, without a value
        return new EvalArguments(
                dataset, name.group(1), name.group(2), perCategory, classifier, examples, fetchMissing);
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
