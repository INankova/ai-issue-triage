package io.github.inankova.triage.jobs.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.inankova.triage.jobs.JobAdmin;
import io.github.inankova.triage.jobs.JobTypeCounts;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The {@code jobs.queue.depth} gauge (DESIGN §15, ROADMAP P8.1). */
class JobQueueMetricsTests {

    private final MeterRegistry meters = new SimpleMeterRegistry();

    private final JobAdmin admin = mock(JobAdmin.class);

    private final JobQueueMetrics metrics = new JobQueueMetrics(admin, meters);

    @Test
    void showsThePendingAndRunningJobsOfEachType() {
        given(admin.counts())
                .willReturn(
                        List.of(new JobTypeCounts("CLASSIFY", 4, 1, 90, 2), new JobTypeCounts("EMBED", 0, 2, 50, 0)));

        metrics.refresh();

        assertThat(depth("CLASSIFY", "pending")).isEqualTo(4);
        assertThat(depth("CLASSIFY", "running")).isEqualTo(1);
        assertThat(depth("EMBED", "pending")).isZero();
        assertThat(depth("EMBED", "running")).isEqualTo(2);
        // Done and dead jobs aren't waiting, so they aren't part of the queue's depth.
        assertThat(meters.find("jobs.queue.depth").tag("status", "done").gauge())
                .isNull();
    }

    @Test
    void showsTheCountsOfTheLatestRefresh() {
        given(admin.counts())
                .willReturn(List.of(new JobTypeCounts("CLASSIFY", 4, 1, 0, 0)))
                .willReturn(List.of(new JobTypeCounts("CLASSIFY", 1, 0, 4, 0)));

        metrics.refresh();
        metrics.refresh();

        assertThat(depth("CLASSIFY", "pending")).isEqualTo(1);
        assertThat(depth("CLASSIFY", "running")).isZero();
    }

    private double depth(String type, String status) {
        return meters.get("jobs.queue.depth")
                .tags("type", type, "status", status)
                .gauge()
                .value();
    }
}
