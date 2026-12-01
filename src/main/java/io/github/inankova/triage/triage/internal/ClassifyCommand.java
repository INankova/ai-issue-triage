package io.github.inankova.triage.triage.internal;

import io.github.inankova.triage.triage.IssueTriage;
import io.github.inankova.triage.triage.SavedTriage;
import io.github.inankova.triage.triage.TriageOutcome.InvalidOutput;
import io.github.inankova.triage.triage.TriageOutcome.Valid;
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
 * Classifies one stored issue with the real model and saves the result (ROADMAP P3.4). It exists only with the
 * {@code classify} profile, which turns the web server off. Combine it with a provider profile:
 *
 * <pre>
 * .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,classify" "-Dspring-boot.run.arguments=--number=39034"
 * </pre>
 */
@Component
@Profile("classify")
class ClassifyCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ClassifyCommand.class);

    private static final String DEFAULT_REPO = "spring-projects/spring-boot";

    private final IssueTriage triage;

    private final Clock clock;

    ClassifyCommand(IssueTriage triage, Clock clock) {
        this.triage = triage;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        String repo = option(args, "repo", DEFAULT_REPO);
        String numberText = option(args, "number", null);
        if (numberText == null) {
            throw new IllegalArgumentException("--number is required, for example --number=39034");
        }
        int number = Integer.parseInt(numberText);

        Instant start = clock.instant();
        SavedTriage saved = triage.triage(repo, number);
        long seconds = Duration.between(start, clock.instant()).toSeconds();
        switch (saved.outcome()) {
            case Valid valid ->
                log.info(
                        "{}#{}: {} (regression {}, confidence {}) in {} s, {}; {}: \"{}\"",
                        repo,
                        number,
                        valid.result().category(),
                        valid.result().regression(),
                        valid.result().confidence(),
                        seconds,
                        saved.reused()
                                ? "reused result #" + saved.id() + " (the issue hasn't changed)"
                                : valid.attempts() + " attempt(s)",
                        saved.status(),
                        valid.result().rationale());
            case InvalidOutput invalid ->
                log.warn("{}#{}: INVALID_OUTPUT in {} s: {}", repo, number, seconds, invalid.error());
        }
    }

    /** The last value given for {@code --name}, or the default. */
    private static String option(ApplicationArguments args, String name, String defaultValue) {
        List<String> values = args.getOptionValues(name);
        return values == null || values.isEmpty() ? defaultValue : values.getLast();
    }
}
