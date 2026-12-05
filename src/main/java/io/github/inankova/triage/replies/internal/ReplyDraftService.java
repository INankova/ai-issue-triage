package io.github.inankova.triage.replies.internal;

import io.github.inankova.triage.issues.Category;
import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.llm.LlmGateway;
import io.github.inankova.triage.llm.LlmResponse;
import io.github.inankova.triage.replies.DraftWithSources;
import io.github.inankova.triage.replies.KnowledgeBase;
import io.github.inankova.triage.replies.KnowledgeSource;
import io.github.inankova.triage.replies.ReplyDraft;
import io.github.inankova.triage.replies.ReplyDraft.Status;
import io.github.inankova.triage.replies.ReplyDrafter;
import io.github.inankova.triage.replies.ReplyKind;
import io.github.inankova.triage.replies.internal.ReplyParser.Invalid;
import io.github.inankova.triage.replies.internal.ReplyParser.Parsed;
import io.github.inankova.triage.replies.internal.ReplyParser.Valid;
import io.github.inankova.triage.replies.internal.ReplyPrompt.Text;
import io.github.inankova.triage.triage.TriageResults;
import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Drafts suggested replies (DESIGN §10, ROADMAP P7.2). An invalid answer gets one retry with the error, as in triage
 * (DESIGN §8.4) and the duplicate judge.
 */
@Service
class ReplyDraftService implements ReplyDrafter {

    /** How many answered issues the model sees: five answers of up to 800 characters keep the prompt short. */
    static final int SOURCES = 5;

    private final IssueRepository issues;

    private final TriageResults triage;

    private final KnowledgeBase knowledge;

    private final LlmGateway gateway;

    private final ReplyDraftStore store;

    private final ReplyPrompt prompt;

    private final Clock clock;

    ReplyDraftService(
            IssueRepository issues,
            TriageResults triage,
            KnowledgeBase knowledge,
            LlmGateway gateway,
            ReplyDraftStore store,
            ReplyProperties properties,
            Clock clock) {
        this.issues = issues;
        this.triage = triage;
        this.knowledge = knowledge;
        this.gateway = gateway;
        this.store = store;
        this.prompt = ReplyPrompt.load(properties.promptVersion());
        this.clock = clock;
    }

    @Override
    public ReplyDraft draft(String repo, int number) {
        return draft(find(repo, number), false).draft();
    }

    @Override
    public ReplyDraft draftAndSave(String repo, int number) {
        Issue issue = find(repo, number);
        ReplyDraft draft = draft(issue, false).draft();
        store.save(issue.getId(), issue.getContentHash(), draft, clock.instant());
        return draft;
    }

    @Override
    public DraftWithSources draftAsWhenOpened(String repo, int number) {
        return draft(find(repo, number), true);
    }

    /** @param asWhenOpened show the model only sources that were closed when the issue was opened */
    private DraftWithSources draft(Issue issue, boolean asWhenOpened) {
        String repo = issue.getRepo();
        int number = issue.getNumber();
        if (isQuestion(repo, number)) {
            ReplyDraft template = new ReplyDraft(
                    number,
                    Status.DRAFT,
                    ReplyKind.STACK_OVERFLOW,
                    StackOverflowReply.BODY,
                    List.of(),
                    List.of(),
                    null,
                    null,
                    null,
                    StackOverflowReply.VERSION,
                    0);
            return new DraftWithSources(template, List.of());
        }

        List<KnowledgeSource> sources = asWhenOpened
                ? knowledge.findSourcesAsWhenOpened(repo, number, SOURCES)
                : knowledge.findSources(repo, number, SOURCES);
        return new DraftWithSources(draftFrom(issue, sources), sources);
    }

    /** Asks the model for a reply from these sources, with one retry after an invalid answer. */
    private ReplyDraft draftFrom(Issue issue, List<KnowledgeSource> sources) {
        int number = issue.getNumber();
        List<Integer> sourceNumbers =
                sources.stream().map(KnowledgeSource::number).toList();
        Text text = new Text(number, issue.getTitle(), issue.getBody());

        LlmResponse response = gateway.chat(prompt.request(text, sources));
        Parsed parsed = ReplyParser.parse(response.text(), sourceNumbers);
        int attempts = 1;
        if (parsed instanceof Invalid(String error)) {
            response = gateway.chat(prompt.retryRequest(text, sources, error));
            parsed = ReplyParser.parse(response.text(), sourceNumbers);
            attempts = 2;
        }
        return switch (parsed) {
            case Valid(ReplyKind kind, String body, List<Integer> citations) ->
                new ReplyDraft(
                        number,
                        Status.DRAFT,
                        kind,
                        body,
                        citations,
                        sourceNumbers,
                        null,
                        response.callId(),
                        response.model(),
                        prompt.version(),
                        attempts);
            case Invalid(String error) ->
                new ReplyDraft(
                        number,
                        Status.INVALID_OUTPUT,
                        null,
                        null,
                        List.of(),
                        sourceNumbers,
                        error,
                        response.callId(),
                        response.model(),
                        prompt.version(),
                        attempts);
        };
    }

    /** True when the newest classification says {@code QUESTION}; an issue never classified is not one. */
    private boolean isQuestion(String repo, int number) {
        return triage.find(repo, number)
                .map(detail -> detail.latest().category() == Category.QUESTION)
                .orElse(false);
    }

    private Issue find(String repo, int number) {
        return issues.findByRepoAndNumber(repo, number)
                .orElseThrow(() -> new IllegalArgumentException("Issue #" + number + " is not stored"));
    }
}
