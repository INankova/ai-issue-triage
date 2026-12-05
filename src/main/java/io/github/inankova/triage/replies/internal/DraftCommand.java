package io.github.inankova.triage.replies.internal;

import io.github.inankova.triage.llm.LlmException;
import io.github.inankova.triage.replies.ReplyDraft;
import io.github.inankova.triage.replies.ReplyDrafter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Drafts replies to stored issues with the real model and saves them (ROADMAP P7.2). It exists only with the
 * {@code draft} profile, which turns the web server off. Combine it with a provider profile:
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,draft" "-Dspring-boot.run.arguments=--number=52939"
 * </pre>
 *
 * <p>Several numbers, separated by commas, are drafted one after another. A failed model call is logged and the next
 * issue goes on.
 */
@Component
@Profile("draft")
class DraftCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DraftCommand.class);

    private static final String REPO = "spring-projects/spring-boot";

    private final ReplyDrafter drafter;

    private final Clock clock;

    DraftCommand(ReplyDrafter drafter, Clock clock) {
        this.drafter = drafter;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> numbers = args.getOptionValues("number");
        if (numbers == null || numbers.isEmpty()) {
            throw new IllegalArgumentException("--number is required, for example --number=52939 or --number=1,2,3");
        }
        List<Integer> parsed = Arrays.stream(numbers.getLast().split(","))
                .map(String::strip)
                .map(Integer::parseInt)
                .toList();
        for (int number : parsed) {
            try {
                draft(number);
            } catch (LlmException e) {
                log.warn("{}#{}: no draft, the model call failed: {}", REPO, number, e.getMessage());
            }
        }
    }

    private void draft(int number) {
        Instant start = clock.instant();
        ReplyDraft draft = drafter.draftAndSave(REPO, number);
        long seconds = Duration.between(start, clock.instant()).toSeconds();
        if (draft.status() == ReplyDraft.Status.INVALID_OUTPUT) {
            log.warn("{}#{}: INVALID_OUTPUT in {} s: {}", REPO, number, seconds, draft.error());
            return;
        }
        log.info(
                "{}#{}: {} in {} s, {} attempt(s); sources {}, cites {}:\n{}",
                REPO,
                number,
                draft.kind(),
                seconds,
                draft.attempts(),
                draft.sources(),
                draft.citations(),
                draft.body());
    }
}
