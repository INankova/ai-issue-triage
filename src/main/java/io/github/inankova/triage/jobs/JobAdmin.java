package io.github.inankova.triage.jobs;

import java.util.List;

/** What the admin page shows about the job queue, and what it can do: run a dead job again (ROADMAP P6.2). */
public interface JobAdmin {

    /** How many jobs of each type are in each status, by type. */
    List<JobTypeCounts> counts();

    /** The dead jobs and those waiting for another try, the most recent failure first, at most {@code limit}. */
    List<FailedJob> failed(int limit);

    /**
     * Gives a dead job a fresh set of tries, due at once: for after someone fixed the cause, such as a stopped Ollama.
     *
     * @return whether it was queued again; {@code false} when no dead job has this id
     */
    boolean runAgain(long id);
}
