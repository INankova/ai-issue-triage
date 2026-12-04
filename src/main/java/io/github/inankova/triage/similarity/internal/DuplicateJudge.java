package io.github.inankova.triage.similarity.internal;

import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.llm.LlmResponse;
import io.github.inankova.triage.similarity.DuplicateDecision;
import io.github.inankova.triage.similarity.DuplicateDecision.Status;
import io.github.inankova.triage.similarity.DuplicateDetector;
import io.github.inankova.triage.similarity.SimilarIssue;
import io.github.inankova.triage.similarity.SimilarIssues;
import io.github.inankova.triage.similarity.internal.JudgePrompt.Text;
import io.github.inankova.triage.similarity.internal.VerdictParser.Invalid;
import io.github.inankova.triage.similarity.internal.VerdictParser.Parsed;
import io.github.inankova.triage.similarity.internal.VerdictParser.Valid;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * The duplicate check (DESIGN §9, ROADMAP P5.5): finds the nearest earlier issues, shows them to the language model with
 * the new issue, and checks its answer. An invalid answer gets one retry with the error, as in triage (DESIGN §8.4).
 */
@Service
class DuplicateJudge implements DuplicateDetector {

    /** How many candidates the judge sees: with the ONNX model, the top 10 holds as many originals as nomic's top 5. */
    static final int CANDIDATES = 10;

    private final SimilarIssues similarIssues;

    private final IssueRepository issues;

    private final LlmGateway gateway;

    private final DuplicateCandidateWriter writer;

    private final Clock clock;

    private final JudgePrompt prompt;

    DuplicateJudge(
            SimilarIssues similarIssues,
            IssueRepository issues,
            LlmGateway gateway,
            DuplicateCandidateWriter writer,
            DuplicateProperties properties,
            Clock clock) {
        this.similarIssues = similarIssues;
        this.issues = issues;
        this.gateway = gateway;
        this.writer = writer;
        this.prompt = JudgePrompt.load(properties.promptVersion());
        this.clock = clock;
    }

    @Override
    public DuplicateDecision judge(String repo, int number) {
        Issue issue = issues.findByRepoAndNumber(repo, number)
                .orElseThrow(() -> new IllegalArgumentException("Issue #" + number + " is not stored"));
        List<Integer> candidates = similarIssues.findSimilar(repo, number, CANDIDATES).stream()
                .map(SimilarIssue::number)
                .toList();
        if (candidates.isEmpty()) {
            return new DuplicateDecision(number, candidates, Status.NO_CANDIDATES, null, null, null, null, null, 0);
        }
        Map<Integer, Issue> byNumber = issues.findByRepoAndNumberIn(repo, candidates).stream()
                .collect(Collectors.toMap(Issue::getNumber, Function.identity()));
        Text issueText = text(issue);
        List<Text> candidateTexts = candidates.stream()
                .map(candidate -> text(byNumber.get(candidate)))
                .toList();

        LlmResponse response = gateway.chat(prompt.request(issueText, candidateTexts));
        Parsed parsed = VerdictParser.parse(response.text(), new HashSet<>(candidates));
        int attempts = 1;
        if (parsed instanceof Invalid(String error)) {
            response = gateway.chat(prompt.retryRequest(issueText, candidateTexts, error));
            parsed = VerdictParser.parse(response.text(), new HashSet<>(candidates));
            attempts = 2;
        }
        return switch (parsed) {
            case Valid(var verdict) ->
                new DuplicateDecision(
                        number,
                        candidates,
                        verdict.duplicateOf() == null ? Status.NOT_DUPLICATE : Status.DUPLICATE,
                        verdict,
                        null,
                        response.callId(),
                        response.model(),
                        prompt.version(),
                        attempts);
            case Invalid(String error) ->
                new DuplicateDecision(
                        number,
                        candidates,
                        Status.INVALID_OUTPUT,
                        null,
                        error,
                        response.callId(),
                        response.model(),
                        prompt.version(),
                        attempts);
        };
    }

    @Override
    public DuplicateDecision check(String repo, int number) {
        DuplicateDecision decision = judge(repo, number);
        if (decision.status() != Status.NO_CANDIDATES) {
            writer.save(repo, decision, clock.instant());
        }
        return decision;
    }

    private static Text text(Issue issue) {
        return new Text(issue.getNumber(), issue.getTitle(), issue.getBody());
    }
}
