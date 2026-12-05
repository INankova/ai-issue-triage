package io.github.inankova.triage.jobs.internal;

import io.github.inankova.triage.jobs.JobAdmin;
import io.github.inankova.triage.jobs.JobTypeCounts;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.MultiGauge;
import io.micrometer.core.instrument.Tags;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * The {@code jobs.queue.depth} gauge (DESIGN §15, ROADMAP P8.1): how many jobs of each type wait for a worker
 * ({@code status=pending}) or are being worked on ({@code status=running}).
 *
 * <p>The counts come from one query over the job table, made every 30 seconds rather than each time the metrics are
 * read, so a monitoring system that scrapes often doesn't load the database. A {@link MultiGauge} holds one value per
 * type and status, because the job types are only known from the table.
 */
class JobQueueMetrics {

    private final JobAdmin admin;

    private final MultiGauge depth;

    JobQueueMetrics(JobAdmin admin, MeterRegistry meters) {
        this.admin = admin;
        this.depth = MultiGauge.builder("jobs.queue.depth")
                .description("Jobs waiting for a worker (pending) or being worked on (running), by type")
                .register(meters);
    }

    /** Reads the counts again. In the app the scheduler calls it at startup and every 30 seconds after. */
    @Scheduled(fixedDelay = 30, timeUnit = TimeUnit.SECONDS)
    void refresh() {
        List<MultiGauge.Row<?>> rows = new ArrayList<>();
        for (JobTypeCounts counts : admin.counts()) {
            rows.add(MultiGauge.Row.of(Tags.of("type", counts.type(), "status", "pending"), counts.pending()));
            rows.add(MultiGauge.Row.of(Tags.of("type", counts.type(), "status", "running"), counts.running()));
        }
        depth.register(rows, true); // true: the rows of this refresh replace those of the last one
    }
}
