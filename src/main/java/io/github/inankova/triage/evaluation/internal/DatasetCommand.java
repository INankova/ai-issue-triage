package io.github.inankova.triage.evaluation.internal;

import io.github.inankova.triage.evaluation.DatasetFiles;
import io.github.inankova.triage.evaluation.DatasetSplit;
import io.github.inankova.triage.evaluation.DatasetSplitter;
import io.github.inankova.triage.evaluation.LabelledIssue;
import io.github.inankova.triage.evaluation.SplitPlan;
import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.issues.GroundTruth;
import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.issues.LabelMapping;
import io.github.inankova.triage.issues.NoiseFilter;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * The command that builds the frozen evaluation datasets (ROADMAP P2.3). It exists only with the {@code datasets}
 * profile, which turns the web server off, so the app writes the files and exits:
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=datasets"
 * </pre>
 *
 * <p>It reads every stored issue, drops noise ({@link NoiseFilter}), maps labels to ground truth
 * ({@link LabelMapping}), splits by time ({@link SplitPlan#V1}) and writes the files to {@code src/test/resources/eval/v1}.
 */
@Component
@Profile("datasets")
class DatasetCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatasetCommand.class);

    private static final String REPO = "spring-projects/spring-boot";

    /** Relative to the working directory, which is the project root when run through Maven. */
    private static final Path FOLDER = Path.of("src", "test", "resources", "eval", SplitPlan.V1.version());

    private final IssueRepository issues;

    DatasetCommand(IssueRepository issues) {
        this.issues = issues;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        List<Issue> stored = issues.findByRepo(REPO);
        List<LabelledIssue> usable = new ArrayList<>();
        int excluded = 0;
        int withoutCategory = 0;
        for (Issue issue : stored) {
            if (NoiseFilter.exclusionOf(issue.getLabels(), issue.isAuthorBot()).isPresent()) {
                excluded++;
                continue;
            }
            Optional<GroundTruth> truth = LabelMapping.groundTruthOf(issue.getLabels());
            if (truth.isEmpty()) {
                withoutCategory++;
                continue;
            }
            usable.add(new LabelledIssue(issue.getNumber(), issue.getCreatedAt(), truth.get()));
        }

        DatasetSplit split = DatasetSplitter.split(usable, SplitPlan.V1);
        String source =
                "%d issues of %s (#%d to #%d): %d excluded by the noise filter, %d without a category, %d usable"
                        .formatted(
                                stored.size(),
                                REPO,
                                stored.stream().mapToInt(Issue::getNumber).min().orElse(0),
                                stored.stream().mapToInt(Issue::getNumber).max().orElse(0),
                                excluded,
                                withoutCategory,
                                usable.size());
        DatasetFiles.write(split, SplitPlan.V1, source, FOLDER);

        log.info("Dataset {} written to {}: {}", SplitPlan.V1.version(), FOLDER.toAbsolutePath(), source);
        log.info(
                "train {}, dev {}, test {} issues",
                split.train().size(),
                split.dev().size(),
                split.test().size());
        warnAboutShortQuotas("dev", split.dev(), SplitPlan.V1.devQuota());
        warnAboutShortQuotas("test", split.test(), SplitPlan.V1.testQuota());
    }

    /** A category with fewer issues than its quota makes a smaller sample; say so instead of hiding it. */
    private static void warnAboutShortQuotas(String name, List<LabelledIssue> sample, Map<Category, Integer> quota) {
        for (Map.Entry<Category, Integer> entry : quota.entrySet()) {
            long taken = sample.stream()
                    .filter(issue -> issue.truth().category() == entry.getKey())
                    .count();
            if (taken < entry.getValue()) {
                log.warn("{}: only {} {} issues for a quota of {}", name, taken, entry.getKey(), entry.getValue());
            }
        }
    }
}
