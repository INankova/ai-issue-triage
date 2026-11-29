package io.github.inankova.triage.issues;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;

/**
 * Leaves out issues that would distort every dataset (EVALUATION §2.1, ROADMAP P2.2): those opened by bots and those
 * carrying a label for automated or copied work. Most of them are created by tools, and a forward port is a copy of an
 * issue for another branch, so keeping it would count the same issue twice.
 *
 * <p>Pull requests are the third exclusion; they never reach the {@code issue} table, because the import skips them
 * (ingestion's {@code IssueSync}).
 *
 * <p>The SQL in DATA.md applies the same list, so its counts are this filter's counts.
 */
public final class NoiseFilter {

    private static final Set<String> EXCLUDED_LABELS =
            Set.of("type: task", "type: dependency-upgrade", "type: epic", "status: forward-port", "status: back-port");

    private NoiseFilter() {}

    /**
     * Why an issue is left out, or empty if it is kept. When both reasons apply, the bot author is reported.
     *
     * @param labels the issue's label names
     * @param authorIsBot whether a GitHub App opened the issue
     */
    public static Optional<Exclusion> exclusionOf(Collection<String> labels, boolean authorIsBot) {
        if (authorIsBot) {
            return Optional.of(Exclusion.BOT_AUTHOR);
        }
        if (labels.stream().anyMatch(EXCLUDED_LABELS::contains)) {
            return Optional.of(Exclusion.EXCLUDED_LABEL);
        }
        return Optional.empty();
    }
}
