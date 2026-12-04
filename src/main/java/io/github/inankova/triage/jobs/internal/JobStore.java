package io.github.inankova.triage.jobs.internal;

import io.github.inankova.triage.jobs.Job;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The {@code job} table (migration V11): adding jobs, claiming them and recording how each try ended (P6.1, P6.2). */
@Component
class JobStore {

    /** How many tries a job gets unless whoever enqueues it says otherwise. */
    static final int DEFAULT_MAX_ATTEMPTS = 5;

    private final JdbcClient jdbc;

    JobStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Adds a job with {@link #DEFAULT_MAX_ATTEMPTS}; see {@link #enqueue(String, String, String, Instant, int)}. */
    Optional<Long> enqueue(String type, String payload, String idempotencyKey, Instant now) {
        return enqueue(type, payload, idempotencyKey, now, DEFAULT_MAX_ATTEMPTS);
    }

    /**
     * Adds a job that is due from {@code now}. It joins the caller's transaction if there is one, so a job enqueued with
     * a domain change commits or rolls back with it (DESIGN §11).
     *
     * @param payload the handler's input as JSON
     * @return the new job's id, or empty when a job with this idempotency key exists already, whatever its status
     */
    Optional<Long> enqueue(String type, String payload, String idempotencyKey, Instant now, int maxAttempts) {
        return jdbc.sql("""
                        INSERT INTO job (type, payload, status, max_attempts, run_after, idempotency_key, created_at,
                                         updated_at)
                        VALUES (:type, CAST(:payload AS jsonb), 'PENDING', :maxAttempts, :now, :key, :now, :now)
                        ON CONFLICT (idempotency_key) DO NOTHING
                        RETURNING id
                        """)
                .param("type", type)
                .param("payload", payload)
                .param("maxAttempts", maxAttempts)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("key", idempotencyKey)
                .query(Long.class)
                .optional();
    }

    /**
     * Claims up to {@code limit} due jobs of one type for a worker, those due longest first, marks them RUNNING and
     * counts the try. The first statement locks the rows it picks with {@code FOR UPDATE SKIP LOCKED}: a worker claiming
     * at the same moment skips them, instead of waiting for them or taking them too. Outside a transaction the statement
     * commits at once, so no row stays locked while its job runs: from then on RUNNING keeps the other workers away.
     */
    List<Job> claim(String type, int limit, String workerId, Instant now) {
        // MATERIALIZED makes PostgreSQL run the locking SELECT once, before the UPDATE. As a plain subquery the planner
        // may run it again inside a join, and with SKIP LOCKED a second run can pick other rows: more than the limit.
        return jdbc.sql("""
                        WITH next AS MATERIALIZED (
                            SELECT id
                            FROM job
                            WHERE type = :type AND status = 'PENDING' AND run_after <= :now
                            ORDER BY run_after, id
                            LIMIT :limit
                            FOR UPDATE SKIP LOCKED
                        )
                        UPDATE job
                        SET status = 'RUNNING', attempts = job.attempts + 1, locked_by = :workerId, locked_at = :now,
                            updated_at = :now
                        FROM next
                        WHERE job.id = next.id
                        RETURNING job.id, job.type, job.payload::text AS payload, job.attempts, job.max_attempts
                        """)
                .param("type", type)
                .param("limit", limit)
                .param("workerId", workerId)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new Job(
                        rs.getLong("id"),
                        rs.getString("type"),
                        rs.getString("payload"),
                        rs.getInt("attempts"),
                        rs.getInt("max_attempts")))
                .list();
    }

    /**
     * Marks a running job done. {@code locked_by} stays, as a record of which worker ran it.
     *
     * @return {@code false} when the job's claim was taken back meanwhile (see {@link #releaseStale}), and nothing
     *     changed
     */
    boolean complete(Job job, Instant now) {
        return jdbc.sql("""
                        UPDATE job
                        SET status = 'DONE', updated_at = :now
                        WHERE id = :id AND status = 'RUNNING' AND attempts = :attempts
                        """)
                        .param("id", job.id())
                        .param("attempts", job.attempts())
                        .param("now", now.atOffset(ZoneOffset.UTC))
                        .update()
                == 1;
    }

    /**
     * Records a failed try that leaves the job tries: it waits until {@code runAfter}, then a worker claims it again.
     *
     * @return {@code false} when the job's claim was taken back meanwhile, and nothing changed
     */
    boolean retry(Job job, String error, Instant runAfter, Instant now) {
        return jdbc.sql("""
                        UPDATE job
                        SET status = 'PENDING', last_error = :error, run_after = :runAfter, updated_at = :now
                        WHERE id = :id AND status = 'RUNNING' AND attempts = :attempts
                        """)
                        .param("error", error)
                        .param("runAfter", runAfter.atOffset(ZoneOffset.UTC))
                        .param("now", now.atOffset(ZoneOffset.UTC))
                        .param("id", job.id())
                        .param("attempts", job.attempts())
                        .update()
                == 1;
    }

    /**
     * Records a failed last try: the job is DEAD, and nobody runs it again unless someone asks to on the admin page.
     *
     * @return {@code false} when the job's claim was taken back meanwhile, and nothing changed
     */
    boolean markDead(Job job, String error, Instant now) {
        return jdbc.sql("""
                        UPDATE job
                        SET status = 'DEAD', last_error = :error, updated_at = :now
                        WHERE id = :id AND status = 'RUNNING' AND attempts = :attempts
                        """)
                        .param("error", error)
                        .param("now", now.atOffset(ZoneOffset.UTC))
                        .param("id", job.id())
                        .param("attempts", job.attempts())
                        .update()
                == 1;
    }

    /**
     * Takes back the jobs claimed before {@code claimedBefore} that are still RUNNING: their worker has most likely
     * stopped, for example because the app was killed in the middle of a job. A job with tries left is due again at
     * once; one whose last try it was is DEAD.
     *
     * <p>Each claim counts a try, so the next claim gives the job a higher {@code attempts}. That number is the claim's
     * token: {@link #complete}, {@link #retry} and {@link #markDead} only change the row while it still matches, so a
     * worker that was only slow, and answers after all, can't overwrite the new claim.
     *
     * @return how many jobs were taken back
     */
    int releaseStale(Instant claimedBefore, Instant now) {
        return jdbc.sql("""
                        UPDATE job
                        SET status = CASE WHEN attempts < max_attempts THEN 'PENDING' ELSE 'DEAD' END,
                            last_error = 'Taken back from ' || locked_by || ', which held it too long and has probably'
                                         || ' stopped',
                            run_after = :now,
                            updated_at = :now
                        WHERE status = 'RUNNING' AND locked_at < :claimedBefore
                        """)
                .param("claimedBefore", claimedBefore.atOffset(ZoneOffset.UTC))
                .param("now", now.atOffset(ZoneOffset.UTC))
                .update();
    }

    /**
     * Gives a dead job {@link #DEFAULT_MAX_ATTEMPTS} more tries, due at once, and clears its error so that it leaves
     * the list of failed jobs. {@code attempts} doesn't go back to 0: it only ever goes up, so it stays a claim's token.
     *
     * @return {@code false} when no dead job has this id
     */
    boolean requeueDead(long id, Instant now) {
        return jdbc.sql("""
                        UPDATE job
                        SET status = 'PENDING', max_attempts = attempts + :moreTries, last_error = NULL,
                            run_after = :now, updated_at = :now
                        WHERE id = :id AND status = 'DEAD'
                        """)
                        .param("moreTries", DEFAULT_MAX_ATTEMPTS)
                        .param("now", now.atOffset(ZoneOffset.UTC))
                        .param("id", id)
                        .update()
                == 1;
    }
}
