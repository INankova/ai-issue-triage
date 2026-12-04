package io.github.inankova.triage.jobs.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** How long a failed job waits before its next try: exponential backoff with jitter (DESIGN §11, ROADMAP P6.2). */
class BackoffTests {

    @Test
    void doublesTheWaitAfterEachFailedTry() {
        Backoff noJitter = new Backoff(() -> 0.999_999); // the top of the jitter range: (almost) the whole wait

        assertThat(noJitter.delay(1)).isCloseTo(Duration.ofSeconds(30), Duration.ofMillis(1));
        assertThat(noJitter.delay(2)).isCloseTo(Duration.ofSeconds(60), Duration.ofMillis(1));
        assertThat(noJitter.delay(3)).isCloseTo(Duration.ofSeconds(120), Duration.ofMillis(1));
        assertThat(noJitter.delay(4)).isCloseTo(Duration.ofSeconds(240), Duration.ofMillis(1));
    }

    @Test
    void jitterPicksAPointBetweenHalfAndAllOfTheWait() {
        // Jobs that failed together, for example while Ollama was down, come back spread out instead of all at once.
        assertThat(new Backoff(() -> 0.0).delay(2)).isEqualTo(Duration.ofSeconds(30));
        assertThat(new Backoff(() -> 0.5).delay(2)).isEqualTo(Duration.ofSeconds(45));
    }

    @Test
    void neverWaitsLongerThanAnHour() {
        Backoff noJitter = new Backoff(() -> 0.999_999);

        assertThat(noJitter.delay(8))
                .isCloseTo(Duration.ofHours(1), Duration.ofMillis(5)); // 30 s × 2^7 would be 64 min
        assertThat(noJitter.delay(1_000)).isCloseTo(Duration.ofHours(1), Duration.ofMillis(5)); // no overflow either
    }

    @Test
    void refusesATryNumberBelowOne() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Backoff(() -> 0.0).delay(0));
    }
}
