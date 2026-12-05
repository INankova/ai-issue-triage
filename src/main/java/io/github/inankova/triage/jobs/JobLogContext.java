package io.github.inankova.triage.jobs;

import org.slf4j.MDC;

/**
 * What every log line of a running job carries, so that the lines of one job and one issue can be found together
 * (DESIGN §15, ROADMAP P8.1). The values live in SLF4J's MDC for the job's thread: the workers put the job id there
 * before a handler runs and clear it all afterwards, and a handler adds the issue once it knows which one it works on.
 *
 * <p>The console shows them as {@code [jobId,issue]} ({@code logging.pattern.correlation}); structured JSON logs carry
 * them as fields.
 */
public final class JobLogContext {

    /** The key of the job's id, such as {@code 42}. */
    public static final String JOB_ID = "jobId";

    /** The key of the issue a job works on, such as {@code spring-projects/spring-boot#43481}. */
    public static final String ISSUE = "issue";

    private JobLogContext() {}

    /** Adds the issue to the context of the running job; the workers remove it when the job ends. */
    public static void putIssue(String repo, int number) {
        MDC.put(ISSUE, repo + "#" + number);
    }
}
