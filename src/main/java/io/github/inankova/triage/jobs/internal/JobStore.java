package io.github.inankova.triage.jobs.internal;

import io.github.inankova.triage.jobs.Job;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The {@code job} table (migration V11): adding jobs, claiming them and recording how each try ended (P6.1). */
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

    /** Marks a running job done. {@code locked_by} stays, as a record of which worker ran it. */
    void complete(long id, Instant now) {
        jdbc.sql("UPDATE job SET status = 'DONE', updated_at = :now WHERE id = :id AND status = 'RUNNING'")
                .param("id", id)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .update();
    }

    /**
     * Records a failed try. While the job has tries left it is due again at once; after its last one it is DEAD.
     * Waiting longer after each failure (backoff) comes with P6.2.
     */
    void fail(Job job, String error, Instant now) {
        String status = job.attempts() < job.maxAttempts() ? "PENDING" : "DEAD";
        jdbc.sql("""
                        UPDATE job
                        SET status = :status, last_error = :error, run_after = :now, updated_at = :now
                        WHERE id = :id AND status = 'RUNNING'
                        """)
                .param("status", status)
                .param("error", error)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("id", job.id())
                .update();
    }
}
