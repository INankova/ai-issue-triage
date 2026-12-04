package io.github.inankova.triage.evaluation.internal;

import io.github.inankova.triage.evaluation.DatasetFiles;
import io.github.inankova.triage.evaluation.DuplicatePair;
import io.github.inankova.triage.evaluation.DuplicateRule;
import io.github.inankova.triage.evaluation.RetrievalEval;
import io.github.inankova.triage.evaluation.RetrievalEval.Document;
import io.github.inankova.triage.evaluation.RetrievalMetrics;
import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.llm.LlmEmbeddings;
import io.github.inankova.triage.llm.LlmGateway;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Measures how well an embedding model finds each duplicate's original (ROADMAP P5.4, EVALUATION §3.2). It embeds every
 * stored issue with the configured embedding model, through the llm gateway, and runs {@link RetrievalEval} over the
 * duplicate pairs of dataset v1. The report goes to {@code eval-output/<time>-retrieval-<model>/}.
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval-retrieval"
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval-retrieval,local" "-Dspring-boot.run.arguments=--spring.ai.model.embedding=ollama --spring.ai.ollama.embedding.model=nomic-embed-text --triage.llm.embedding.provider=ollama --triage.llm.embedding.model=nomic-embed-text --retrieval.prefixes=nomic"
 * </pre>
 */
@Component
@Profile("eval-retrieval")
class RetrievalEvalCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RetrievalEvalCommand.class);

    private static final String REPO = "spring-projects/spring-boot";

    /** The purpose logged in {@code llm_call}. */
    static final String PURPOSE = "eval-retrieval";

    /** Relative to the working directory, which is the project root when run through Maven. */
    private static final Path DUPLICATES = Path.of("src", "test", "resources", "eval", "v1", "duplicates.csv");

    private static final Path OUTPUT = Path.of("eval-output");

    private static final DateTimeFormatter FOLDER_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private static final int BATCH_SIZE = 32;

    /** A progress line every this many embedded texts. */
    private static final int LOG_EVERY = 2_000;

    private final IssueRepository issues;

    private final LlmGateway gateway;

    private final Clock clock;

    RetrievalEvalCommand(IssueRepository issues, LlmGateway gateway, Clock clock) {
        this.issues = issues;
        this.gateway = gateway;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        Prefixes prefixes = Prefixes.from(args.getOptionValues("retrieval.prefixes"));
        List<DuplicatePair> pairs = DatasetFiles.readDuplicates(DUPLICATES);
        List<Document> documents = issues.findByRepo(REPO).stream()
                .map(issue -> new Document(
                        issue.getNumber(), issue.getCreatedAt(), EmbeddingText.of(issue.getTitle(), issue.getBody())))
                .toList();
        log.info("Ranking the originals of {} duplicate pairs among {} issues", pairs.size(), documents.size());

        Instant start = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        AtomicReference<String> model = new AtomicReference<>("unknown");
        AtomicInteger embedded = new AtomicInteger();
        List<Integer> ranks = RetrievalEval.ranks(
                documents,
                pairs,
                texts -> {
                    LlmEmbeddings embeddings = gateway.embed(PURPOSE, texts);
                    model.set(embeddings.model());
                    int done = embedded.addAndGet(texts.size());
                    if (done / LOG_EVERY != (done - texts.size()) / LOG_EVERY) {
                        log.info("{} texts embedded, {} so far", done, Duration.between(start, clock.instant()));
                    }
                    return embeddings.vectors();
                },
                prefixes.query(),
                prefixes.document(),
                BATCH_SIZE);
        Duration took = Duration.between(start, clock.instant());

        Path folder = OUTPUT.resolve(
                FOLDER_TIME.format(start) + "-retrieval-" + model.get().replaceAll("[^A-Za-z0-9.-]", "-"));
        Files.createDirectories(folder);
        Files.writeString(folder.resolve("ranks.csv"), ranksCsv(pairs, ranks));
        Files.writeString(
                folder.resolve("summary.md"),
                summary(model.get(), prefixes, start, documents.size(), pairs, ranks, embedded.get(), took));
        RetrievalMetrics all = RetrievalMetrics.of(ranks);
        log.info(
                "{}: recall@1 {}, recall@5 {}, recall@10 {}, MRR {}; {} texts embedded in {}; report in {}",
                model.get(),
                decimal(all.recallAt1()),
                decimal(all.recallAt5()),
                decimal(all.recallAt10()),
                decimal(all.mrr()),
                embedded.get(),
                took,
                folder.toAbsolutePath());
    }

    /** One row per pair, issue numbers only (CLAUDE.md): where the original ranked, 0 when not in the top 10. */
    private static String ranksCsv(List<DuplicatePair> pairs, List<Integer> ranks) {
        StringBuilder csv = new StringBuilder("duplicate,original,rule,rank\n");
        for (int i = 0; i < pairs.size(); i++) {
            DuplicatePair pair = pairs.get(i);
            csv.append(pair.duplicate())
                    .append(',')
                    .append(pair.original())
                    .append(',')
                    .append(pair.rule())
                    .append(',')
                    .append(ranks.get(i))
                    .append('\n');
        }
        return csv.toString();
    }

    private static String summary(
            String model,
            Prefixes prefixes,
            Instant start,
            int candidates,
            List<DuplicatePair> pairs,
            List<Integer> ranks,
            int embedded,
            Duration took) {
        RetrievalMetrics all = RetrievalMetrics.of(ranks);
        RetrievalMetrics byComment = RetrievalMetrics.of(ranksFor(pairs, ranks, DuplicateRule.DUPLICATE_OF));
        RetrievalMetrics byMaintainer = RetrievalMetrics.of(ranksFor(pairs, ranks, DuplicateRule.MAINTAINER_REFERENCE));
        return String.format(
                Locale.ROOT,
                """
                # Retrieval eval: %s on duplicates v1

                Started %s · %d pairs · %d candidate issues · exact cosine search over earlier issues only
                · prefixes: %s

                | Metric | All (%d) | DUPLICATE_OF (%d) | MAINTAINER_REFERENCE (%d) |
                |---|---:|---:|---:|
                | recall@1 | %.3f | %.3f | %.3f |
                | recall@5 | %.3f | %.3f | %.3f |
                | recall@10 | %.3f | %.3f | %.3f |
                | MRR | %.3f | %.3f | %.3f |

                Embedding: %d texts in %s (%.1f texts/s).
                """,
                model,
                start,
                pairs.size(),
                candidates,
                prefixes.description(),
                all.pairs(),
                byComment.pairs(),
                byMaintainer.pairs(),
                all.recallAt1(),
                byComment.recallAt1(),
                byMaintainer.recallAt1(),
                all.recallAt5(),
                byComment.recallAt5(),
                byMaintainer.recallAt5(),
                all.recallAt10(),
                byComment.recallAt10(),
                byMaintainer.recallAt10(),
                all.mrr(),
                byComment.mrr(),
                byMaintainer.mrr(),
                embedded,
                took,
                took.toMillis() == 0 ? 0 : embedded / (took.toMillis() / 1000.0));
    }

    private static List<Integer> ranksFor(List<DuplicatePair> pairs, List<Integer> ranks, DuplicateRule rule) {
        List<Integer> selected = new ArrayList<>();
        for (int i = 0; i < pairs.size(); i++) {
            if (pairs.get(i).rule() == rule) {
                selected.add(ranks.get(i));
            }
        }
        return selected;
    }

    private static String decimal(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    /**
     * The task prefixes a model was trained with. nomic-embed-text expects {@code search_query: } before a query and
     * {@code search_document: } before a document; all-MiniLM-L6-v2 expects none. A named preset avoids passing a
     * trailing space through the shell.
     */
    record Prefixes(String query, String document) {

        static Prefixes from(List<String> option) {
            String name = option == null || option.isEmpty() ? "none" : option.getFirst();
            return switch (name) {
                case "none" -> new Prefixes("", "");
                case "nomic" -> new Prefixes("search_query: ", "search_document: ");
                default -> throw new IllegalArgumentException("--retrieval.prefixes is none or nomic, not " + name);
            };
        }

        String description() {
            return query.isEmpty() && document.isEmpty()
                    ? "none"
                    : "query \"" + query + "\", document \"" + document + "\"";
        }
    }
}
