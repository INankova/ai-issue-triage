package io.github.inankova.triage.jobs;

/** Where a job is in the queue (DESIGN §11). */
public enum JobStatus {
    /** Waiting until its {@code run_after}, then for a worker to claim it. */
    PENDING,
    /** Claimed by a worker, which is running it. */
    RUNNING,
    /** Finished without an error. */
    DONE,
    /** Failed on its last try; nobody runs it again unless someone asks to on the admin page. */
    DEAD
}
