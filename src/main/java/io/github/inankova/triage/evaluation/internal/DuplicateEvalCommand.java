package io.github.inankova.triage.evaluation.internal;

import io.github.inankova.triage.evaluation.DatasetFiles;
import io.github.inankova.triage.evaluation.DatasetRow;
import io.github.inankova.triage.evaluation.DuplicateEvalMetrics;
import io.github.inankova.triage.evaluation.DuplicateEvalMetrics.JudgedCase;
import io.github.inankova.triage.evaluation.DuplicatePair;
import io.github.inankova.triage.evaluation.SplitPlan;
import io.github.inankova.triage.llm.LlmException;
import io.github.inankova.triage.llm.LlmUsage;
import io.github.inankova.triage.llm.LlmUsageSummary;
import io.github.inankova.triage.similarity.DuplicateDecision;
import io.github.inankova.triage.similarity.DuplicateDecision.Status;
import io.github.inankova.triage.similarity.DuplicateDetector;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Measures the duplicate judge's final decisions (ROADMAP P5.5, EVALUATION §3.2). It judges a seeded sample of known
 * duplicates (pairs v1) and of dev issues without a known duplicate, through the same {@link DuplicateDetector} the app
 * uses, without storing anything. The report goes to {@code eval-output/<time>-duplicates-judge/}.
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval-duplicates,local"
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval-duplicates,local" "-Dspring-boot.run.arguments=--duplicates.positives=100 --duplicates.negatives=100"
 * </pre>
 */
@Component
@Profile("eval-duplicates")
class DuplicateEvalCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DuplicateEvalCommand.class);

    private static final String REPO = "spring-projects/spring-boot";

    /** Relative to the working directory, which is the project root when run through Maven. */
    private static final Path DATASET = Path.of("src", "test", "resources", "eval", "v1");

    private static final Path OUTPUT = Path.of("eval-output");

    private static final DateTimeFormatter FOLDER_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    /** 722 of the 20,000 imported issues are marked as duplicates (EVALUATION §2.3). */
    private static final double REAL_SHARE_OF_DUPLICATES = 722.0 / 20_000;

    private static final int DEFAULT_SAMPLE = 50;

    private final DuplicateDetector detector;

    private final LlmUsage llmUsage;

    private final Clock clock;

    DuplicateEvalCommand(DuplicateDetector detector, LlmUsage llmUsage, Clock clock) {
        this.detector = detector;
        this.llmUsage = llmUsage;
        this.clock = clock;
    }

    /** One issue to judge, with its known original or {@code null}. */
    private record Case(int number, Integer original) {}

    /** A judged case for the report. */
    private record Result(Case judged, DuplicateDecision decision, boolean callFailed) {}

    @Override
    public void run(ApplicationArguments args) throws IOException {
        int positives = option(args, "duplicates.positives", DEFAULT_SAMPLE);
        int negatives = option(args, "duplicates.negatives", DEFAULT_SAMPLE);
        // Skipping the first ones of each shuffled list gives a separate sample, for trying a prompt out on other
        // issues
        // than the ones it is finally measured on.
        int skip = option(args, "duplicates.skip", 0);
        List<Case> cases = sample(positives, negatives, skip);
        log.info(
                "Judging {} known duplicates and {} issues without one, after skipping {}", positives, negatives, skip);

        Instant start = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        List<Result> results = new ArrayList<>();
        for (Case judged : cases) {
            try {
                results.add(new Result(judged, detector.judge(REPO, judged.number()), false));
            } catch (LlmException e) {
                results.add(
                        new Result(judged, null, true)); // counted as "no decision"; one failure doesn't stop the run
            }
            if (results.size() % 10 == 0) {
                log.info(
                        "{} of {} judged, {} so far",
                        results.size(),
                        cases.size(),
                        Duration.between(start, clock.instant()));
            }
        }
        LlmUsageSummary usage = llmUsage.summarize("duplicate-judge", start, clock.instant());
        DuplicateEvalMetrics metrics = DuplicateEvalMetrics.of(results.stream()
                .map(result -> new JudgedCase(
                        result.judged().original(),
                        result.decision() != null
                                && result.judged().original() != null
                                && result.decision()
                                        .candidates()
                                        .contains(result.judged().original()),
                        result.decision() == null ? null : result.decision().duplicateOf()))
                .toList());

        String promptVersion = results.stream()
                .filter(result -> result.decision() != null && result.decision().promptVersion() != null)
                .map(result -> result.decision().promptVersion())
                .findFirst()
                .orElse("unknown");
        Path folder = OUTPUT.resolve(FOLDER_TIME.format(start) + "-duplicates-judge-" + promptVersion);
        Files.createDirectories(folder);
        Files.writeString(folder.resolve("cases.csv"), casesCsv(results));
        Files.writeString(folder.resolve("summary.md"), summary(promptVersion, skip, start, results, metrics, usage));
        log.info(
                "Precision {}, recall {} (ceiling {}), false-positive rate {}, precision at {}% duplicates {}; report in {}",
                decimal(metrics.precision()),
                decimal(metrics.recall()),
                decimal(metrics.retrievedOriginal()),
                decimal(metrics.falsePositiveRate()),
                String.format(Locale.ROOT, "%.1f", REAL_SHARE_OF_DUPLICATES * 100),
                decimal(metrics.precisionAtShare(REAL_SHARE_OF_DUPLICATES)),
                folder.toAbsolutePath());
    }

    /**
     * The duplicates of a seeded sample of pairs, and a seeded sample of dev issues that are not the duplicate in any
     * pair, shuffled together with the dataset's seed so the same command picks the same issues.
     */
    private static List<Case> sample(int positives, int negatives, int skip) throws IOException {
        Random random = new Random(SplitPlan.V1.seed());
        List<DuplicatePair> pairs = new ArrayList<>(DatasetFiles.readDuplicates(DATASET.resolve("duplicates.csv")));
        Collections.shuffle(pairs, random);
        Set<Integer> duplicates = pairs.stream().map(DuplicatePair::duplicate).collect(Collectors.toSet());
        List<Integer> dev = new ArrayList<>(DatasetFiles.readSplit(DATASET.resolve("dev.csv")).stream()
                .map(DatasetRow::number)
                .filter(number -> !duplicates.contains(number))
                .toList());
        Collections.shuffle(dev, random);

        List<Case> cases = new ArrayList<>();
        pairs.stream()
                .skip(skip)
                .limit(positives)
                .forEach(pair -> cases.add(new Case(pair.duplicate(), pair.original())));
        dev.stream().skip(skip).limit(negatives).forEach(number -> cases.add(new Case(number, null)));
        Collections.shuffle(cases, random);
        return cases;
    }

    /** One row per judged issue, issue numbers only (CLAUDE.md). */
    private static String casesCsv(List<Result> results) {
        StringBuilder csv = new StringBuilder("number,original,original_retrieved,status,duplicate_of,attempts\n");
        for (Result result : results) {
            DuplicateDecision decision = result.decision();
            Integer original = result.judged().original();
            csv.append(result.judged().number())
                    .append(',')
                    .append(original == null ? "" : original)
                    .append(',')
                    .append(decision != null
                            && original != null
                            && decision.candidates().contains(original))
                    .append(',')
                    .append(result.callFailed() ? "CALL_FAILED" : decision.status())
                    .append(',')
                    .append(decision == null || decision.duplicateOf() == null ? "" : decision.duplicateOf())
                    .append(',')
                    .append(decision == null ? 0 : decision.attempts())
                    .append('\n');
        }
        return csv.toString();
    }

    private static String summary(
            String promptVersion,
            int skip,
            Instant start,
            List<Result> results,
            DuplicateEvalMetrics metrics,
            LlmUsageSummary usage) {
        long invalid = results.stream()
                .filter(result -> result.decision() != null && result.decision().status() == Status.INVALID_OUTPUT)
                .count();
        long retried = results.stream()
                .filter(result -> result.decision() != null && result.decision().attempts() == 2)
                .count();
        long failed = results.stream().filter(Result::callFailed).count();
        return String.format(
                Locale.ROOT,
                """
                # Duplicate judge eval: prompt %s, top %d candidates

                Started %s · %d known duplicates (pairs v1) · %d dev issues without a known duplicate · first %d of each
                seeded list skipped · model %s

                | Metric | Value |
                |---|---:|
                | **Precision** of "duplicate" decisions | %.3f (%d of %d) |
                | **Recall** of duplicates | %.3f (%d of %d) |
                | Original among the candidates (ceiling for recall) | %.3f (%d of %d) |
                | Recall when the original was among the candidates | %.3f |
                | Issues without a known duplicate called a duplicate | %.3f (%d of %d) |
                | Precision expected at the real share of duplicates (%.1f%%) | %.3f |
                | Invalid output after the retry / answers that needed the retry / failed calls | %d / %d / %d |

                Model calls: %d, p50 latency %.1f s, p95 %.1f s, cost $%s.
                """,
                promptVersion,
                10,
                start,
                metrics.duplicates(),
                metrics.nonDuplicates(),
                skip,
                usage.models().isEmpty() ? "unknown" : usage.models(),
                metrics.precision(),
                metrics.truePositives(),
                metrics.truePositives() + metrics.falsePositives(),
                metrics.recall(),
                metrics.truePositives(),
                metrics.duplicates(),
                metrics.retrievedOriginal(),
                metrics.retrieved(),
                metrics.duplicates(),
                metrics.recallWhenRetrieved(),
                metrics.falsePositiveRate(),
                metrics.nonDuplicatesFlagged(),
                metrics.nonDuplicates(),
                REAL_SHARE_OF_DUPLICATES * 100,
                metrics.precisionAtShare(REAL_SHARE_OF_DUPLICATES),
                invalid,
                retried,
                failed,
                usage.calls(),
                usage.p50LatencyMs() / 1000,
                usage.p95LatencyMs() / 1000,
                usage.costUsd().stripTrailingZeros().toPlainString());
    }

    private static int option(ApplicationArguments args, String name, int defaultValue) {
        List<String> values = args.getOptionValues(name);
        return values == null ? defaultValue : Integer.parseInt(values.getFirst());
    }

    private static String decimal(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }
}
