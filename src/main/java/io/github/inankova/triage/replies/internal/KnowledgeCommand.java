package io.github.inankova.triage.replies.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Builds the knowledge base for suggested replies (ROADMAP P7.1). It makes one GitHub request per closed issue with
 * comments, about 4,700 for the 20,000 imported issues, so it needs {@code GITHUB_TOKEN} (5,000 requests an hour).
 * It works out what is left each time it starts, so a stopped run continues where it stopped, and {@code --limit} checks
 * only that many issues:
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=knowledge"
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=knowledge" "-Dspring-boot.run.arguments=--limit=100"
 * </pre>
 */
@Component
@Profile("knowledge")
class KnowledgeCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeCommand.class);

    private static final String REPO = "spring-projects/spring-boot";

    private final KnowledgeBaseBuilder builder;

    private final KnowledgeSourceStore store;

    private final Clock clock;

    KnowledgeCommand(KnowledgeBaseBuilder builder, KnowledgeSourceStore store, Clock clock) {
        this.builder = builder;
        this.store = store;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> limit = args.getOptionValues("limit");
        Instant start = clock.instant();
        KnowledgeBaseBuilder.Result result =
                builder.build(REPO, limit == null ? Integer.MAX_VALUE : Integer.parseInt(limit.getFirst()));
        log.info(
                "Fetched the comments of {} issues in {}: {} answered by a maintainer; {} left out by the rules."
                        + " The knowledge base holds {} sources.",
                result.fetched(),
                Duration.between(start, clock.instant()),
                result.answered(),
                result.leftOut(),
                store.countSources(REPO));
    }
}
