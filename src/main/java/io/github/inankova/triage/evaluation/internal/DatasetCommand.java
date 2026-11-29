package io.github.inankova.triage.evaluation.internal;

import io.github.inankova.triage.evaluation.CommentText;
import io.github.inankova.triage.evaluation.DatasetFiles;
import io.github.inankova.triage.evaluation.DatasetSplit;
import io.github.inankova.triage.evaluation.DatasetSplitter;
import io.github.inankova.triage.evaluation.DatasetVersion;
import io.github.inankova.triage.evaluation.DuplicatePair;
import io.github.inankova.triage.evaluation.DuplicatePairs;
import io.github.inankova.triage.evaluation.LabelledIssue;
import io.github.inankova.triage.evaluation.SplitPlan;
import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.issues.GroundTruth;
import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueCommentRepository;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.issues.LabelMapping;
import io.github.inankova.triage.issues.NoiseFilter;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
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
 * The command that builds the frozen evaluation datasets (ROADMAP P2.3, P2.4). It exists only with the {@code datasets}
 * profile, which turns the web server off, so the app writes the files and exits:
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=datasets"
 * </pre>
 *
 * <p>It reads every stored issue and drops noise ({@link NoiseFilter}). For classification it maps labels to ground
 * truth ({@link LabelMapping}) and splits by time ({@link SplitPlan#V1}). For duplicates it finds each duplicate's
 * original in its comments ({@link DuplicatePairs}). It writes the files to {@code src/test/resources/eval/v1}.
 */
@Component
@Profile("datasets")
class DatasetCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatasetCommand.class);

    private static final String REPO = "spring-projects/spring-boot";

    private static final int SPOT_CHECK_SIZE = 30;

    /** Relative to the working directory, which is the project root when run through Maven. */
    private static final Path FOLDER = Path.of("src", "test", "resources", "eval", SplitPlan.V1.version());

    private final IssueRepository issues;

    private final IssueCommentRepository comments;

    DatasetCommand(IssueRepository issues, IssueCommentRepository comments) {
        this.issues = issues;
        this.comments = comments;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        List<Issue> stored = issues.findByRepo(REPO);
        Map<Integer, Instant> kept = new HashMap<>(); // issues that pass the noise filter, with or without a category
        List<LabelledIssue> usable = new ArrayList<>();
        int withoutCategory = 0;
        for (Issue issue : stored) {
            if (NoiseFilter.exclusionOf(issue.getLabels(), issue.isAuthorBot()).isPresent()) {
                continue;
            }
            kept.put(issue.getNumber(), issue.getCreatedAt());
            Optional<GroundTruth> truth = LabelMapping.groundTruthOf(issue.getLabels());
            if (truth.isEmpty()) {
                withoutCategory++;
                continue;
            }
            usable.add(new LabelledIssue(issue.getNumber(), issue.getCreatedAt(), truth.get()));
        }

        DatasetSplit split = DatasetSplitter.split(usable, SplitPlan.V1);
        List<DuplicatePair> duplicates = duplicatePairs(kept);
        List<DuplicatePair> spotCheck = DuplicatePairs.sample(duplicates, SPOT_CHECK_SIZE, SplitPlan.V1.seed());
        String source =
                "%d issues of %s (#%d to #%d): %d excluded by the noise filter, %d without a category, %d usable"
                        .formatted(
                                stored.size(),
                                REPO,
                                stored.stream().mapToInt(Issue::getNumber).min().orElse(0),
                                stored.stream().mapToInt(Issue::getNumber).max().orElse(0),
                                stored.size() - kept.size(),
                                withoutCategory,
                                usable.size());
        DatasetFiles.write(new DatasetVersion(SplitPlan.V1, source, split, duplicates, spotCheck), FOLDER);

        log.info("Dataset {} written to {}: {}", SplitPlan.V1.version(), FOLDER.toAbsolutePath(), source);
        log.info(
                "train {}, dev {}, test {} issues; {} duplicate pairs",
                split.train().size(),
                split.dev().size(),
                split.test().size(),
                duplicates.size());
        warnAboutShortQuotas("dev", split.dev(), SplitPlan.V1.devQuota());
        warnAboutShortQuotas("test", split.test(), SplitPlan.V1.testQuota());
    }

    /** One pair for each kept duplicate whose comments name a kept, older issue. */
    private List<DuplicatePair> duplicatePairs(Map<Integer, Instant> kept) {
        List<DuplicatePair> pairs = new ArrayList<>();
        for (Issue duplicate : issues.findDuplicates(REPO)) {
            if (!kept.containsKey(duplicate.getNumber())) {
                continue;
            }
            List<CommentText> texts = comments.findByIssueIdOrderByCreatedAtAsc(duplicate.getId()).stream()
                    .map(comment -> new CommentText(comment.getAuthorAssociation(), comment.getBody()))
                    .toList();
            DuplicatePairs.find(duplicate.getNumber(), duplicate.getCreatedAt(), texts, kept)
                    .ifPresent(pairs::add);
        }
        pairs.sort(Comparator.comparingInt(DuplicatePair::duplicate));
        return pairs;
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
