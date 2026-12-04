package io.github.inankova.triage.similarity.internal;

import io.github.inankova.triage.issues.Issue;
import io.github.inankova.triage.issues.IssueContentHash;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.similarity.IssueEmbeddings;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * The embedding backfill (ROADMAP P5.2): embeds every stored issue that has no embedding, or one made from an older
 * text, in batches. It works out what is left each time it starts, so a stopped run continues where it stopped, and an
 * edited issue is embedded again on the next run.
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=embed"
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=embed" "-Dspring-boot.run.arguments=--batch-size=64"
 * </pre>
 */
@Component
@Profile("embed")
class EmbedCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EmbedCommand.class);

    private static final String REPO = "spring-projects/spring-boot";

    /** Texts per model call; the ONNX model embeds a batch in one pass. */
    private static final int DEFAULT_BATCH_SIZE = 32;

    /** A progress line every this many batches. */
    private static final int LOG_EVERY = 20;

    private final IssueRepository issues;

    private final IssueEmbeddingStore store;

    private final IssueEmbeddings embeddings;

    private final Clock clock;

    EmbedCommand(IssueRepository issues, IssueEmbeddingStore store, IssueEmbeddings embeddings, Clock clock) {
        this.issues = issues;
        this.store = store;
        this.embeddings = embeddings;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> batchSize = args.getOptionValues("batch-size");
        Result result = backfill(REPO, batchSize == null ? DEFAULT_BATCH_SIZE : Integer.parseInt(batchSize.getFirst()));
        log.info(
                "Embedded {} issues in {} ({} issues/s); {} were up to date",
                result.embedded(),
                result.duration(),
                String.format(Locale.ROOT, "%.1f", result.issuesPerSecond()),
                result.upToDate());
    }

    /** Embeds what is missing or stale, {@code batchSize} issues per model call, lowest id first. */
    Result backfill(String repo, int batchSize) {
        if (batchSize < 1) {
            throw new IllegalArgumentException("--batch-size must be at least 1, was " + batchSize);
        }
        Instant start = clock.instant();
        List<IssueContentHash> all = issues.findContentHashes(repo);
        List<Long> backlog = EmbeddingBacklog.of(all, store.contentHashes());
        log.info("{} of {} issues need an embedding", backlog.size(), all.size());

        int embedded = 0;
        for (int from = 0; from < backlog.size(); from += batchSize) {
            List<Long> ids = backlog.subList(from, Math.min(from + batchSize, backlog.size()));
            List<Issue> batch = issues.findByIdIn(ids);
            embedded += embeddings.embed(batch);
            if ((from / batchSize + 1) % LOG_EVERY == 0) {
                log.info(
                        "{} of {} embedded, {} so far",
                        embedded,
                        backlog.size(),
                        Duration.between(start, clock.instant()));
            }
        }
        return new Result(embedded, all.size() - backlog.size(), Duration.between(start, clock.instant()));
    }

    /**
     * What a backfill did.
     *
     * @param upToDate issues whose embedding was already made from their current text
     */
    record Result(int embedded, int upToDate, Duration duration) {

        double issuesPerSecond() {
            double seconds = duration.toMillis() / 1000.0;
            return seconds == 0 ? 0 : embedded / seconds;
        }
    }
}
