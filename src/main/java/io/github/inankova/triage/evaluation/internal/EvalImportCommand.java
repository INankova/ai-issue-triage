package io.github.inankova.triage.evaluation.internal;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Imports eval runs written before {@code eval_run} existed (ROADMAP P4.4): reads every {@code report.json} under
 * {@code eval-output/} and stores its headline numbers. A run that is stored already is skipped, so running it again
 * is safe.
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=eval-import"
 * </pre>
 */
@Component
@Profile("eval-import")
class EvalImportCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EvalImportCommand.class);

    /** Relative to the working directory, which is the project root when run through Maven. */
    private static final Path OUTPUT = Path.of("eval-output");

    private final EvalRunStore store;

    EvalImportCommand(EvalRunStore store) {
        this.store = store;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        int imported = importFrom(OUTPUT);
        log.info("Imported {} eval runs from {}", imported, OUTPUT.toAbsolutePath());
    }

    /** Imports every {@code <run>/report.json} in {@code output}, oldest folder first; returns how many were new. */
    int importFrom(Path output) throws IOException {
        List<Path> reports;
        try (Stream<Path> folders = Files.list(output)) {
            reports = folders.sorted() // folder names start with the time, so this is oldest first
                    .map(folder -> folder.resolve("report.json"))
                    .filter(Files::isRegularFile)
                    .toList();
        }
        int imported = 0;
        for (Path report : reports) {
            if (store.save(ReportJson.read(report))) {
                imported++;
            }
        }
        return imported;
    }
}
