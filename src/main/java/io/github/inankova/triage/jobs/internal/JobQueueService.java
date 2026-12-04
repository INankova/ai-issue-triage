package io.github.inankova.triage.jobs.internal;

import io.github.inankova.triage.jobs.JobQueue;
import java.time.Clock;
import org.springframework.stereotype.Component;

/** The {@link JobQueue} other modules use: {@link JobStore#enqueue} at the clock's current time. */
@Component
class JobQueueService implements JobQueue {

    private final JobStore store;

    private final Clock clock;

    JobQueueService(JobStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Override
    public boolean enqueue(String type, String payload, String idempotencyKey) {
        return store.enqueue(type, payload, idempotencyKey, clock.instant()).isPresent();
    }
}
