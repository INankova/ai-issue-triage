package io.github.inankova.triage.evaluation.internal;

import io.github.inankova.triage.evaluation.DatasetFiles;
import io.github.inankova.triage.evaluation.DatasetRow;
import io.github.inankova.triage.evaluation.ReplyAgreement;
import io.github.inankova.triage.evaluation.ReplyAgreement.Criterion;
import io.github.inankova.triage.evaluation.ReplyCase;
import io.github.inankova.triage.evaluation.ReplyCase.Status;
import io.github.inankova.triage.evaluation.ReplyEvalMetrics;
import io.github.inankova.triage.evaluation.ReplyJudge;
import io.github.inankova.triage.evaluation.ReplyJudge.Verdict;
import io.github.inankova.triage.evaluation.ReplyScoreFiles;
import io.github.inankova.triage.evaluation.ReplyScores;
import io.github.inankova.triage.evaluation.ReplySet;
import io.github.inankova.triage.evaluation.ReplyToJudge;
import io.github.inankova.triage.evaluation.SplitPlan;
import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.llm.LlmException;
import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.llm.LlmUsage;
import io.github.inankova.triage.llm.LlmUsageSummary;
import io.github.inankova.triage.replies.DraftWithSources;
import io.github.inankova.triage.replies.KnowledgeBase;
import io.github.inankova.triage.replies.KnowledgeSource;
import io.github.inankova.triage.replies.ReplyDraft;
import io.github.inankova.triage.replies.ReplyDrafter;
import io.github.inankova.triage.replies.ReplyKind;
import io.github.inankova.triage.similarity.EmbeddingText;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * The reply eval (ROADMAP P7.4, EVALUATION §3.4). It drafts a reply for each issue of the reply set, as if the issue
 * had just been opened, and has an LLM judge score each draft against the maintainers' real answer. Nothing is stored
 * in {@code reply_draft}. The report goes to {@code eval-output/<time>-replies-<prompt>/}, with a form for scoring the
 * same replies by hand; {@code --replies.agreement} then compares the two.
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval-replies,local" "-Dspring-boot.run.arguments=--replies.judge-model=llama3.1:8b"
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval-replies" "-Dspring-boot.run.arguments=--replies.agreement=eval-output/20261205-120000-replies-v1"
 * </pre>
 */
@Component
@Profile("eval-replies")
class ReplyEvalCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ReplyEvalCommand.class);

    private static final String REPO = "spring-projects/spring-boot";

    /** Relative to the working directory, which is the project root when run through Maven. */
    private static final Path DATASET = Path.of("src", "test", "resources", "eval", "v1");

    private static final Path REPLY_SET = DATASET.resolve("replies.csv");

    private static final Path OUTPUT = Path.of("eval-output");

    private static final DateTimeFormatter FOLDER_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private static final String JUDGE_PROMPT = "v1";

    /** The sources' answers in the review page are cut like in the prompts, so a person sees what the models saw. */
    private static final int MAX_ANSWER_CHARS = 800;

    private static final int MAX_REAL_ANSWER_CHARS = 1_500;

    private final ReplyDrafter drafter;

    private final KnowledgeBase knowledge;

    private final IssueRepository issues;

    private final LlmGateway gateway;

    private final LlmUsage llmUsage;

    private final Clock clock;

    ReplyEvalCommand(
            ReplyDrafter drafter,
            KnowledgeBase knowledge,
            IssueRepository issues,
            LlmGateway gateway,
            LlmUsage llmUsage,
            Clock clock) {
        this.drafter = drafter;
        this.knowledge = knowledge;
        this.issues = issues;
        this.gateway = gateway;
        this.llmUsage = llmUsage;
        this.clock = clock;
    }

    /**
     * One issue's reply with what it was made from, for the report. The draft and the real answer are {@code null} when
     * a model call failed before them; the verdict is {@code null} unless the judge answered.
     */
    private record Result(
            DatasetRow row,
            Issue issue,
            DraftWithSources drafted,
            String realAnswer,
            Verdict verdict,
            String failure,
            ReplyCase scored) {}

    @Override
    public void run(ApplicationArguments args) throws IOException {
        List<String> agreement = args.getOptionValues("replies.agreement");
        if (agreement != null) {
            agreement(Path.of(agreement.getFirst()));
            return;
        }
        List<String> judgeModels = args.getOptionValues("replies.judge-model");
        String judgeModel = judgeModels == null ? null : judgeModels.getFirst();
        ReplyJudge judge = new ReplyJudge(gateway, JUDGE_PROMPT, judgeModel);
        List<DatasetRow> replySet = replySet();
        log.info(
                "Drafting and judging {} replies; the judge is {}",
                replySet.size(),
                judgeModel == null ? "the configured model" : judgeModel);

        // All drafts first, then all verdicts: two models in turn would make Ollama swap them in and out of memory.
        Instant start = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        List<Result> drafted = new ArrayList<>();
        for (DatasetRow row : replySet) {
            drafted.add(draft(row));
            progress("drafted", drafted.size(), replySet.size(), start);
        }
        List<Result> results = new ArrayList<>();
        for (Result result : drafted) {
            results.add(result.scored() != null ? result : judge(result, judge));
            progress("judged", results.size(), replySet.size(), start);
        }
        Instant end = clock.instant();
        LlmUsageSummary drafting = llmUsage.summarize("reply", start, end);
        LlmUsageSummary judging = llmUsage.summarize("reply-judge", start, end);

        List<ReplyCase> cases = results.stream().map(Result::scored).toList();
        ReplyEvalMetrics metrics = ReplyEvalMetrics.of(cases);
        String promptVersion = results.stream()
                .filter(result ->
                        result.drafted() != null && result.drafted().draft().kind() != ReplyKind.STACK_OVERFLOW)
                .map(result -> result.drafted().draft().promptVersion())
                .findFirst()
                .orElse("unknown");
        Path folder = OUTPUT.resolve(FOLDER_TIME.format(start) + "-replies-" + promptVersion);
        Files.createDirectories(folder);
        ReplyScoreFiles.writeJudgeScores(cases, folder.resolve(ReplyScoreFiles.JUDGE_SCORES));
        ReplyScoreFiles.writeHumanForm(cases, folder.resolve(ReplyScoreFiles.HUMAN_SCORES));
        Files.writeString(folder.resolve("review.md"), review(results));
        Files.writeString(folder.resolve("judge.md"), judgeNotes(results));
        Files.writeString(
                folder.resolve("summary.md"),
                summary(promptVersion, judge.promptVersion(), start, results, metrics, drafting, judging));
        log.info(
                "Grounded {}, cites {}, correct {}, appropriate {}, all four {}; report in {}",
                decimal(metrics.rate(metrics.grounded())),
                decimal(metrics.rate(metrics.cites())),
                decimal(metrics.rate(metrics.correct())),
                decimal(metrics.rate(metrics.appropriate())),
                decimal(metrics.rate(metrics.allFour())),
                folder.toAbsolutePath());
    }

    /**
     * Drafts one reply. The result's {@code scored} is still {@code null} when the draft waits for the judge. A failed
     * model call is recorded, and doesn't stop the run.
     */
    private Result draft(DatasetRow row) {
        int number = row.number();
        Issue issue = issues.findByRepoAndNumber(REPO, number)
                .orElseThrow(() -> new IllegalStateException("Issue #" + number + " of the reply set is not stored"));
        DraftWithSources drafted;
        try {
            drafted = drafter.draftAsWhenOpened(REPO, number);
        } catch (LlmException e) {
            return new Result(row, issue, null, null, null, "drafting call failed", unscored(row, null));
        }
        if (drafted.draft().status() == ReplyDraft.Status.INVALID_OUTPUT) {
            ReplyCase invalid = new ReplyCase(number, row.truth().category(), Status.INVALID_DRAFT, null, null);
            return new Result(row, issue, drafted, null, null, null, invalid);
        }
        String realAnswer = knowledge
                .answerOn(REPO, number)
                .orElseThrow(() -> new IllegalStateException("Issue #" + number + " has no maintainer answer"));
        return new Result(row, issue, drafted, realAnswer, null, null, null);
    }

    /** Has the judge score a valid draft. */
    private static Result judge(Result drafted, ReplyJudge judge) {
        DatasetRow row = drafted.row();
        Issue issue = drafted.issue();
        ReplyDraft draft = drafted.drafted().draft();
        ReplyToJudge reply = new ReplyToJudge(
                row.number(),
                issue.getTitle(),
                issue.getBody(),
                draft.kind(),
                draft.body(),
                drafted.drafted().sources(),
                drafted.realAnswer());
        Verdict verdict;
        try {
            verdict = judge.judge(reply);
        } catch (LlmException e) {
            return new Result(
                    row,
                    issue,
                    drafted.drafted(),
                    drafted.realAnswer(),
                    null,
                    "judge call failed",
                    unscored(row, draft.kind()));
        }
        ReplyCase scored = verdict.scores() == null
                ? unscored(row, draft.kind())
                : new ReplyCase(row.number(), row.truth().category(), Status.SCORED, draft.kind(), verdict.scores());
        return new Result(row, issue, drafted.drafted(), drafted.realAnswer(), verdict, null, scored);
    }

    private void progress(String done, int count, int total, Instant start) {
        if (count % 5 == 0 || count == total) {
            log.info("{} of {} replies {}, {} so far", count, total, done, Duration.between(start, clock.instant()));
        }
    }

    private static ReplyCase unscored(DatasetRow row, ReplyKind kind) {
        return new ReplyCase(row.number(), row.truth().category(), Status.UNSCORED, kind, null);
    }

    /**
     * The frozen reply set, or, on the first run, a new one picked from the dev issues that have a maintainer answer
     * and written to {@code replies.csv}, numbers and categories only.
     */
    private List<DatasetRow> replySet() throws IOException {
        if (Files.exists(REPLY_SET)) {
            return DatasetFiles.readSplit(REPLY_SET);
        }
        List<DatasetRow> dev = DatasetFiles.readSplit(DATASET.resolve("dev.csv"));
        Set<Integer> answered = dev.stream()
                .map(DatasetRow::number)
                .filter(number -> knowledge.answerOn(REPO, number).isPresent())
                .collect(Collectors.toSet());
        List<DatasetRow> replySet = ReplySet.pick(dev, answered, SplitPlan.V1.seed());
        DatasetFiles.writeSplit(replySet, REPLY_SET);
        log.info(
                "{} of {} dev issues have a maintainer answer; froze {} of them in {}",
                answered.size(),
                dev.size(),
                replySet.size(),
                REPLY_SET);
        return replySet;
    }

    /** Compares the judge's scores with a person's, from the files of an earlier run, without calling a model. */
    private void agreement(Path folder) throws IOException {
        Map<Integer, ReplyScores> judge = ReplyScoreFiles.readJudgeScores(folder.resolve(ReplyScoreFiles.JUDGE_SCORES));
        Map<Integer, ReplyScores> human = ReplyScoreFiles.readHumanScores(folder.resolve(ReplyScoreFiles.HUMAN_SCORES));
        ReplyAgreement agreement = ReplyAgreement.of(judge, human);
        Map<Integer, ReplyScores> judgeOnBoth = judge.entrySet().stream()
                .filter(entry -> human.containsKey(entry.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        String report = String.format(
                Locale.ROOT,
                """
                # Reply eval: judge–human agreement

                %s · %d replies scored by both the judge and a person

                | Criterion | Agreement | Cohen's kappa | Passes (judge) | Passes (person) | Judge trusted (≥ %.0f%%) |
                |---|---:|---:|---:|---:|---|
                %s
                %s
                %s

                Below %.0f%% agreement, only the person's scores count for that criterion (EVALUATION §3.4).
                """,
                folder,
                agreement.compared(),
                ReplyAgreement.TRUSTED * 100,
                agreementRow("Grounded", agreement.grounded(), judgeOnBoth, human, ReplyScores::grounded),
                agreementRow("Correct", agreement.correct(), judgeOnBoth, human, ReplyScores::correct),
                agreementRow("Appropriate", agreement.appropriate(), judgeOnBoth, human, ReplyScores::appropriate),
                ReplyAgreement.TRUSTED * 100);
        Files.writeString(folder.resolve("agreement.md"), report);
        log.info(
                "Agreement on {} replies: grounded {}, correct {}, appropriate {}; report in {}",
                agreement.compared(),
                decimal(agreement.grounded().rate()),
                decimal(agreement.correct().rate()),
                decimal(agreement.appropriate().rate()),
                folder.resolve("agreement.md").toAbsolutePath());
    }

    private static String agreementRow(
            String name,
            Criterion criterion,
            Map<Integer, ReplyScores> judge,
            Map<Integer, ReplyScores> human,
            Predicate<ReplyScores> passes) {
        return String.format(
                Locale.ROOT,
                "| %s | %.3f (%d of %d) | %s | %d | %d | %s |",
                name,
                criterion.rate(),
                criterion.agreed(),
                criterion.compared(),
                Double.isNaN(criterion.kappa()) ? "n/a" : decimal(criterion.kappa()),
                judge.values().stream().filter(passes).count(),
                human.values().stream().filter(passes).count(),
                criterion.judgeTrusted() ? "yes" : "**no**");
    }

    private static String summary(
            String promptVersion,
            String judgePrompt,
            Instant start,
            List<Result> results,
            ReplyEvalMetrics metrics,
            LlmUsageSummary drafting,
            LlmUsageSummary judging) {
        long retried = results.stream()
                .filter(result ->
                        result.drafted() != null && result.drafted().draft().attempts() == 2)
                .count();
        StringBuilder byKind = new StringBuilder();
        for (ReplyKind kind : ReplyKind.values()) {
            List<ReplyCase> ofKind = results.stream()
                    .map(Result::scored)
                    .filter(reply -> reply.kind() == kind && reply.status() == Status.SCORED)
                    .toList();
            if (!ofKind.isEmpty()) {
                ReplyEvalMetrics kindMetrics = ReplyEvalMetrics.of(ofKind);
                byKind.append(String.format(
                        Locale.ROOT,
                        "| %s | %d | %d | %d | %d | %d |%n",
                        kind,
                        ofKind.size(),
                        kindMetrics.grounded(),
                        kindMetrics.correct(),
                        kindMetrics.appropriate(),
                        kindMetrics.allFour()));
            }
        }
        return String.format(
                Locale.ROOT,
                """
                # Reply eval: reply prompt %s, judge prompt %s

                Started %s · %d dev issues with a maintainer answer (`replies.csv`) · sources closed before each issue \
                was opened · drafts by %s · judge %s

                | Criterion | Passes | Rate |
                |---|---:|---:|
                | Grounded | %d of %d | %.3f |
                | Cites (checked in code) | %d of %d | %.3f |
                | Correct | %d of %d | %.3f |
                | Appropriate | %d of %d | %.3f |
                | **All four** | %d of %d | **%.3f** |

                Invalid drafts after the retry: %d (they fail every criterion) · drafts that needed the retry: %d · \
                unscored (a failed call or an invalid judge answer): %d

                | Kind (scored replies) | Replies | Grounded | Correct | Appropriate | All four |
                |---|---:|---:|---:|---:|---:|
                %s
                Drafting calls: %d, p50 latency %.1f s, p95 %.1f s. Judge calls: %d, p50 latency %.1f s, p95 %.1f s. \
                Cost $%s.

                The judge's scores are trusted for a criterion only if they agree with a person's on at least 80%% of \
                the replies (`--replies.agreement`, EVALUATION §3.4).
                """,
                promptVersion,
                judgePrompt,
                start,
                metrics.replies(),
                drafting.models().isEmpty() ? "no model" : drafting.models(),
                judging.models().isEmpty() ? "no model" : judging.models(),
                metrics.grounded(),
                metrics.measured(),
                metrics.rate(metrics.grounded()),
                metrics.cites(),
                metrics.measured(),
                metrics.rate(metrics.cites()),
                metrics.correct(),
                metrics.measured(),
                metrics.rate(metrics.correct()),
                metrics.appropriate(),
                metrics.measured(),
                metrics.rate(metrics.appropriate()),
                metrics.allFour(),
                metrics.measured(),
                metrics.rate(metrics.allFour()),
                metrics.invalidDrafts(),
                retried,
                metrics.unscored(),
                byKind,
                drafting.calls(),
                drafting.p50LatencyMs() / 1000,
                drafting.p95LatencyMs() / 1000,
                judging.calls(),
                judging.p50LatencyMs() / 1000,
                judging.p95LatencyMs() / 1000,
                drafting.costUsd().add(judging.costUsd()).stripTrailingZeros().toPlainString());
    }

    /**
     * The page a person scores the replies from: for each issue what the models saw, the draft and the real answer,
     * without the judge's scores. It holds issue text, so it stays in the git-ignored {@code eval-output/}.
     */
    private static String review(List<Result> results) {
        StringBuilder page = new StringBuilder("""
                # Reply eval: replies to score by hand

                For each reply with a row in `human-scores.csv`, write 1 (passes) or 0 (fails) in each column. Rows left \
                empty are skipped, so scoring only some replies is fine.

                - **grounded:** everything the reply states comes from the issue or the sources it was shown. A reply \
                that only asks questions is grounded.
                - **correct:** nothing in it contradicts the maintainers' real answer, and it doesn't send the user in \
                another direction.
                - **appropriate:** polite, and the right kind of reply: an answer when the sources answer the issue, a \
                request only for information the issue lacks, Stack Overflow for usage questions.

                """);
        for (Result result : results) {
            Issue issue = result.issue();
            page.append("## #")
                    .append(issue.getNumber())
                    .append(" · ")
                    .append(result.row().truth().category())
                    .append("\n\n")
                    .append(issue.getHtmlUrl())
                    .append("\n\n**The issue, as the models saw it:**\n\n")
                    .append(quoted(EmbeddingText.of(issue.getTitle(), issue.getBody())))
                    .append("\n\n");
            if (result.drafted() == null) {
                page.append("_Not scored: ").append(result.failure()).append("._\n\n");
                continue;
            }
            page.append("**Sources the model was shown** (closed before the issue was opened):\n\n");
            if (result.drafted().sources().isEmpty()) {
                page.append("None.\n\n");
            }
            for (KnowledgeSource source : result.drafted().sources()) {
                page.append("- #")
                        .append(source.number())
                        .append(' ')
                        .append(source.title().strip())
                        .append("\n\n")
                        .append(quoted(cut(source.answer(), MAX_ANSWER_CHARS)).indent(2))
                        .append('\n');
            }
            ReplyDraft draft = result.drafted().draft();
            if (draft.status() == ReplyDraft.Status.INVALID_OUTPUT) {
                page.append("**No reply:** the model's answer stayed invalid (")
                        .append(draft.error())
                        .append("). Nothing to score.\n\n");
                continue;
            }
            page.append("**The draft** (")
                    .append(draft.kind())
                    .append("):\n\n")
                    .append(quoted(draft.body()))
                    .append("\n\n**The maintainers' real answer:**\n\n")
                    .append(quoted(cut(result.realAnswer(), MAX_REAL_ANSWER_CHARS)))
                    .append("\n\n");
            if (result.scored().status() != Status.SCORED) {
                page.append("_Not scored by the judge, so not in the form: ")
                        .append(
                                result.failure() != null
                                        ? result.failure()
                                        : result.verdict().error())
                        .append("._\n\n");
            }
        }
        return page.toString();
    }

    /** The judge's scores and reasons, kept apart from the review page so a person scores without seeing them. */
    private static String judgeNotes(List<Result> results) {
        StringBuilder page = new StringBuilder("# Reply eval: the judge's scores and reasons\n\n");
        for (Result result : results) {
            page.append("- **#").append(result.row().number()).append("** ");
            Verdict verdict = result.verdict();
            if (verdict == null) {
                page.append("not judged\n");
            } else if (verdict.scores() == null) {
                page.append("invalid answer after ")
                        .append(verdict.attempts())
                        .append(" attempts: ")
                        .append(verdict.error())
                        .append('\n');
            } else {
                ReplyScores scores = verdict.scores();
                page.append(String.format(
                        Locale.ROOT,
                        "grounded %d, correct %d, appropriate %d (attempts %d): %s%n",
                        scores.grounded() ? 1 : 0,
                        scores.correct() ? 1 : 0,
                        scores.appropriate() ? 1 : 0,
                        verdict.attempts(),
                        verdict.rationale()));
            }
        }
        return page.toString();
    }

    /** Text as a Markdown quote, so a heading or a list in it stays inside the quote. */
    private static String quoted(String text) {
        return text.strip().lines().map(line -> "> " + line).collect(Collectors.joining("\n"));
    }

    private static String cut(String text, int maxChars) {
        String stripped = text.strip();
        return stripped.length() > maxChars ? stripped.substring(0, maxChars).strip() + " [...]" : stripped;
    }

    private static String decimal(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }
}
