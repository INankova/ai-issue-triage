package io.github.inankova.triage.jobs.internal;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleSupplier;

/**
 * How long a failed job waits before its next try (DESIGN §11, ROADMAP P6.2): exponential backoff with jitter. The wait
 * doubles after each failed try, from 30 seconds up to at most an hour. Jitter then picks a random point between half
 * and all of it, so that jobs which failed together, for example while Ollama was down, don't all come back in the
 * same second.
 */
final class Backoff {

    static final Duration FIRST_WAIT = Duration.ofSeconds(30);

    static final Duration LONGEST_WAIT = Duration.ofHours(1);

    private final DoubleSupplier random;

    /** @param random gives a number from 0 (inclusive) to 1 (exclusive); the tests pass a fixed one */
    Backoff(DoubleSupplier random) {
        this.random = random;
    }

    /** With real jitter, for the app. */
    static Backoff withRandomJitter() {
        return new Backoff(() -> ThreadLocalRandom.current().nextDouble());
    }

    /** The wait after try number {@code attempts} failed: about 30 s after the first, 60 s after the second, ... */
    Duration delay(int attempts) {
        if (attempts < 1) {
            throw new IllegalArgumentException("Tries are counted from 1, not " + attempts);
        }
        // 30 s × 2^(attempts - 1). The exponent stops at 20, far past the hour, so the number can't overflow.
        long seconds = FIRST_WAIT.toSeconds() * (1L << Math.min(attempts - 1, 20));
        long capped = Math.min(seconds, LONGEST_WAIT.toSeconds());
        double share = 0.5 + random.getAsDouble() / 2; // between half (0.5) and all (1.0) of the wait
        return Duration.ofMillis(Math.round(capped * 1000 * share));
    }
}
