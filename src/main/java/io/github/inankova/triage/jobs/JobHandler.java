package io.github.inankova.triage.jobs;

/**
 * Runs the jobs of one type (DESIGN §11). A module that wants work done in the background implements this as a Spring
 * bean, and the workers find it by its {@link #type()}.
 *
 * <p>A job can run more than once: a failed job is tried again, and a worker can stop after the work is done but before
 * the job is marked done. So a handler must be safe to run again, for example by checking the issue's content hash
 * first.
 */
public interface JobHandler {

    /** The job type this handler runs, such as {@code EMBED}. */
    String type();

    /** How many jobs of this type one app instance runs at the same time: 1 unless the handler says otherwise. */
    default int concurrency() {
        return 1;
    }

    /**
     * Does the work. Returning means the job is done; throwing means this try failed, and the job is tried again until
     * it runs out of attempts.
     */
    void handle(Job job) throws Exception;
}
