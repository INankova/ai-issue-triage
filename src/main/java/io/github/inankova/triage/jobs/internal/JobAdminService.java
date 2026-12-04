package io.github.inankova.triage.jobs.internal;

import io.github.inankova.triage.jobs.FailedJob;
import io.github.inankova.triage.jobs.JobAdmin;
import io.github.inankova.triage.jobs.JobStatus;
import io.github.inankova.triage.jobs.JobTypeCounts;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The admin page's view of the job table (ROADMAP P6.2): plain SQL reads, and requeueing through {@link JobStore}. */
@Component
class JobAdminService implements JobAdmin {

    private final JdbcClient jdbc;

    private final JobStore store;

    private final Clock clock;

    JobAdminService(JdbcClient jdbc, JobStore store, Clock clock) {
        this.jdbc = jdbc;
        this.store = store;
        this.clock = clock;
    }

    @Override
    public List<JobTypeCounts> counts() {
        // FILTER counts only the rows that match, so one pass over the table gives every column.
        return jdbc.sql("""
                        SELECT type,
                               count(*) FILTER (WHERE status = 'PENDING') AS pending,
                               count(*) FILTER (WHERE status = 'RUNNING') AS running,
                               count(*) FILTER (WHERE status = 'DONE')    AS done,
                               count(*) FILTER (WHERE status = 'DEAD')    AS dead
                        FROM job
                        GROUP BY type
                        ORDER BY type
                        """)
                .query((rs, row) -> new JobTypeCounts(
                        rs.getString("type"),
                        rs.getLong("pending"),
                        rs.getLong("running"),
                        rs.getLong("done"),
                        rs.getLong("dead")))
                .list();
    }

    @Override
    public List<FailedJob> failed(int limit) {
        // A PENDING job with an error has failed at least once and waits for its next try.
        return jdbc.sql("""
                        SELECT id, type, idempotency_key, status, attempts, max_attempts, last_error, run_after,
                               updated_at
                        FROM job
                        WHERE status = 'DEAD' OR (status = 'PENDING' AND last_error IS NOT NULL)
                        ORDER BY updated_at DESC, id DESC
                        LIMIT :limit
                        """)
                .param("limit", limit)
                .query((rs, row) -> new FailedJob(
                        rs.getLong("id"),
                        rs.getString("type"),
                        rs.getString("idempotency_key"),
                        JobStatus.valueOf(rs.getString("status")),
                        rs.getInt("attempts"),
                        rs.getInt("max_attempts"),
                        rs.getString("last_error"),
                        rs.getObject("run_after", OffsetDateTime.class).toInstant(),
                        rs.getObject("updated_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    @Override
    public boolean runAgain(long id) {
        return store.requeueDead(id, clock.instant());
    }
}
