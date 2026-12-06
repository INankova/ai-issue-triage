package io.github.inankova.triage.evaluation.internal;

import io.github.inankova.triage.evaluation.Baselines;
import io.github.inankova.triage.evaluation.Classifier;
import io.github.inankova.triage.evaluation.DatasetFiles;
import io.github.inankova.triage.evaluation.DatasetRow;
import io.github.inankova.triage.evaluation.DatasetSample;
import io.github.inankova.triage.evaluation.EvalCase;
import io.github.inankova.triage.evaluation.EvalOutcome;
import io.github.inankova.triage.evaluation.EvalReport;
import io.github.inankova.triage.evaluation.EvalRun;
import io.github.inankova.triage.evaluation.EvalRunner;
import io.github.inankova.triage.evaluation.IssueText;
import io.github.inankova.triage.evaluation.KnnClassifier;
import io.github.inankova.triage.evaluation.LlmClassifier;
import io.github.inankova.triage.evaluation.Prediction;
import io.github.inankova.triage.evaluation.ReportFiles;
import io.github.inankova.triage.evaluation.SplitPlan;
import io.github.inankova.triage.evaluation.TrainPool;
import io.github.inankova.triage.evaluation.TrainPool.Example;
import io.github.inankova.triage.ingestion.IssueSync;
import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.llm.LlmUsage;
import io.github.inankova.triage.llm.LlmUsageSummary;
import io.github.inankova.triage.triage.TriageClassifier;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * The eval command (EVALUATION §7, ROADMAP P2.6, P3.6). It exists only with the {@code eval} profile, which turns the
 * web server off, so the app runs one evaluation and exits:
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval" "-Dspring-boot.run.arguments=--eval.dataset=classification-v1-dev --eval.classifier=b1"
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval,local" "-Dspring-boot.run.arguments=--eval.dataset=classification-v1-dev-50 --eval.classifier=llm --triage.classification.prompt-version=v1"
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval" "-Dspring-boot.run.arguments=--eval.dataset=classification-v1-dev --eval.classifier=b2"
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval,local" "-Dspring-boot.run.arguments=--eval.dataset=classification-v1-dev-50 --eval.classifier=llm --triage.classification.prompt-version=v4 --eval.examples=4"
 * </pre>
 *
 * <p>It reads the dataset's issue numbers and expected labels from {@code src/test/resources/eval}, the issue text from
 * the database, runs the classifier and writes {@code report.json} and {@code summary.md} to a new folder under
 * {@code eval-output/} (git-ignored). For the language model it also sums up the logged calls of the run. The headline
 * numbers also go to {@code eval_run}, for the metrics dashboard (P4.4).
 *
 * <p>With {@code --eval.fetch-missing} it first fetches the dataset issues that aren't stored from GitHub. The eval in
 * GitHub Actions needs that, as it starts with an empty database (P8.5, {@code .github/workflows/eval.yml}).
 */
@Component
@Profile("eval")
class EvalCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EvalCommand.class);

    private static final String REPO = "spring-projects/spring-boot";

    /** Relative to the working directory, which is the project root when run through Maven. */
    private static final Path DATASETS = Path.of("src", "test", "resources", "eval");

    private static final Path OUTPUT = Path.of("eval-output");

    private static final DateTimeFormatter FOLDER_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    /** A long model run logs how far it got every this many issues. */
    private static final int PROGRESS_EVERY = 10;

    /** The purpose the train pool's and the issues' embedding calls are logged under (P5.6). */
    private static final String EMBEDDING_PURPOSE = "eval-embedding";

    private static final int EMBEDDING_BATCH = 32;

    private final IssueRepository issues;

    private final TriageClassifier triage;

    private final LlmGateway gateway;

    private final LlmUsage llmUsage;

    private final EvalRunStore runs;

    private final MissingIssues missingIssues;

    private final Clock clock;

    EvalCommand(
            IssueRepository issues,
            TriageClassifier triage,
            LlmGateway gateway,
            LlmUsage llmUsage,
            EvalRunStore runs,
            IssueSync sync,
            Clock clock) {
        this.issues = issues;
        this.triage = triage;
        this.gateway = gateway;
        this.llmUsage = llmUsage;
        this.runs = runs;
        this.missingIssues = new MissingIssues(issues, sync);
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        EvalArguments arguments = EvalArguments.from(args);
        List<DatasetRow> train = DatasetFiles.readSplit(arguments.trainFile(DATASETS));
        List<DatasetRow> rows = DatasetFiles.readSplit(arguments.datasetFile(DATASETS));
        if (arguments.perCategory() != null) {
            rows = DatasetSample.stratified(rows, arguments.perCategory(), SplitPlan.V1.seed());
        }
        if (arguments.fetchMissing()) {
            int fetched = missingIssues.fetch(
                    REPO, rows.stream().map(DatasetRow::number).toList());
            log.info("Fetched {} dataset issues that weren't stored from GitHub", fetched);
        }
        boolean usesModel = arguments.classifier().equalsIgnoreCase("llm");
        Classifier classifier = switch (arguments.classifier().toLowerCase(Locale.ROOT)) {
            case "llm" ->
                arguments.examples() > 0
                        ? new LlmClassifier(triage, trainPool(train), arguments.examples())
                        : new LlmClassifier(triage);
            case "b2" -> new KnnClassifier(trainPool(train));
            default -> Baselines.create(arguments.classifier(), train);
        };
        List<EvalCase> cases = casesFor(rows);

        Instant startedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS); // seconds are precise enough for a report
        log.info("Evaluating {} on {} ({} issues)", classifier.name(), arguments.dataset(), cases.size());
        List<EvalOutcome> outcomes = EvalRunner.run(withProgress(classifier, cases.size(), startedAt), cases);
        LlmUsageSummary usage =
                usesModel ? llmUsage.summarize(TriageClassifier.PURPOSE, startedAt, clock.instant()) : null;
        EvalReport report = EvalReport.of(arguments.dataset(), classifier.name(), startedAt, outcomes, usage);
        Path folder =
                OUTPUT.resolve(FOLDER_TIME.format(startedAt) + "-" + classifier.name() + "-" + arguments.dataset());
        ReportFiles.write(report, folder);
        runs.save(EvalRun.of(report));

        log.info(
                "Macro-F1 {}, accuracy {}, coverage at 95% precision {}, invalid output {} / {}; report in {}",
                decimal(report.metrics().macroF1()),
                decimal(report.metrics().accuracy()),
                decimal(report.coverageAt95()),
                decimal(report.invalidBeforeRetry()),
                decimal(report.invalidAfterRetry()),
                folder.toAbsolutePath());
    }

    /**
     * The train pool with its issues' text and embeddings, for the kNN baseline and few-shot examples (P5.6). Embedding
     * the 2,264 train issues with the ONNX model takes about a minute; every call goes through the llm gateway.
     */
    private TrainPool trainPool(List<DatasetRow> train) {
        List<Integer> numbers = train.stream().map(DatasetRow::number).toList();
        Map<Integer, Issue> byNumber = issues.findByRepoAndNumberIn(REPO, numbers).stream()
                .collect(Collectors.toMap(Issue::getNumber, Function.identity()));
        List<Example> examples = train.stream()
                .map(row -> {
                    Issue issue = byNumber.get(row.number());
                    if (issue == null) {
                        throw new IllegalStateException("Train issue #" + row.number()
                                + " is not in the database. Import the issues first (docs/DATA.md).");
                    }
                    return new Example(row.number(), row.truth().category(), issue.getTitle(), issue.getBody());
                })
                .toList();
        log.info("Embedding the train pool: {} issues", examples.size());
        return TrainPool.of(
                examples, texts -> gateway.embed(EMBEDDING_PURPOSE, texts).vectors(), EMBEDDING_BATCH);
    }

    /** Pairs each dataset row with its issue's title and body. Every issue must be in the database. */
    private List<EvalCase> casesFor(List<DatasetRow> rows) {
        List<Integer> numbers = rows.stream().map(DatasetRow::number).toList();
        Map<Integer, Issue> byNumber = issues.findByRepoAndNumberIn(REPO, numbers).stream()
                .collect(Collectors.toMap(Issue::getNumber, Function.identity()));
        List<Integer> missing =
                numbers.stream().filter(number -> !byNumber.containsKey(number)).toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException(missing.size() + " dataset issues are not in the database, for example #"
                    + missing.getFirst() + ". Import the issues first (docs/DATA.md), or add --eval.fetch-missing.");
        }
        return rows.stream()
                .map(row -> {
                    Issue issue = byNumber.get(row.number());
                    return new EvalCase(
                            row.number(), row.truth().category(), new IssueText(issue.getTitle(), issue.getBody()));
                })
                .toList();
    }

    /** The same classifier, logging every {@value #PROGRESS_EVERY} issues how far the run got and how long it took. */
    private Classifier withProgress(Classifier classifier, int total, Instant startedAt) {
        return new Classifier() {

            private int done;

            @Override
            public String name() {
                return classifier.name();
            }

            @Override
            public Prediction classify(IssueText issue) {
                Prediction prediction = classifier.classify(issue);
                done++;
                if (done % PROGRESS_EVERY == 0 || done == total) {
                    log.info(
                            "{} of {} issues done in {} min",
                            done,
                            total,
                            Duration.between(startedAt, clock.instant()).toMinutes());
                }
                return prediction;
            }
        };
    }

    private static String decimal(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }
}
