package io.github.inankova.triage.evaluation.internal;

import io.github.inankova.triage.evaluation.Baselines;
import io.github.inankova.triage.evaluation.Classifier;
import io.github.inankova.triage.evaluation.DatasetFiles;
import io.github.inankova.triage.evaluation.DatasetRow;
import io.github.inankova.triage.evaluation.EvalCase;
import io.github.inankova.triage.evaluation.EvalOutcome;
import io.github.inankova.triage.evaluation.EvalReport;
import io.github.inankova.triage.evaluation.EvalRunner;
import io.github.inankova.triage.evaluation.IssueText;
import io.github.inankova.triage.evaluation.ReportFiles;
import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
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
 * The eval command (EVALUATION §7, ROADMAP P2.6). It exists only with the {@code eval} profile, which turns the web
 * server off, so the app runs one evaluation and exits:
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval" "-Dspring-boot.run.arguments=--eval.dataset=classification-v1-dev --eval.classifier=b1"
 * </pre>
 *
 * <p>It reads the dataset's issue numbers and expected labels from {@code src/test/resources/eval}, the issue text from
 * the database, runs the classifier and writes {@code report.json} and {@code summary.md} to a new folder under
 * {@code eval-output/} (git-ignored).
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

    private final IssueRepository issues;

    private final Clock clock;

    EvalCommand(IssueRepository issues, Clock clock) {
        this.issues = issues;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        EvalArguments arguments = EvalArguments.from(args);
        List<DatasetRow> train = DatasetFiles.readSplit(arguments.trainFile(DATASETS));
        List<DatasetRow> rows = DatasetFiles.readSplit(arguments.datasetFile(DATASETS));
        Classifier classifier = Baselines.create(arguments.classifier(), train);
        List<EvalCase> cases = casesFor(rows);

        Instant startedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS); // seconds are precise enough for a report
        log.info("Evaluating {} on {} ({} issues)", classifier.name(), arguments.dataset(), cases.size());
        List<EvalOutcome> outcomes = EvalRunner.run(classifier, cases);
        EvalReport report = EvalReport.of(arguments.dataset(), classifier.name(), startedAt, outcomes);
        Path folder =
                OUTPUT.resolve(FOLDER_TIME.format(startedAt) + "-" + classifier.name() + "-" + arguments.dataset());
        ReportFiles.write(report, folder);

        log.info(
                "Macro-F1 {}, accuracy {}, coverage at 95% precision {}; report in {}",
                decimal(report.metrics().macroF1()),
                decimal(report.metrics().accuracy()),
                decimal(report.coverageAt95()),
                folder.toAbsolutePath());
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
                    + missing.getFirst() + ". Import the issues first (docs/DATA.md).");
        }
        return rows.stream()
                .map(row -> {
                    Issue issue = byNumber.get(row.number());
                    return new EvalCase(
                            row.number(), row.truth().category(), new IssueText(issue.getTitle(), issue.getBody()));
                })
                .toList();
    }

    private static String decimal(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }
}
