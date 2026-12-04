package io.github.inankova.triage.jobs.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.inankova.triage.TestcontainersConfiguration;
import io.github.inankova.triage.jobs.Job;
import io.github.inankova.triage.jobs.JobHandler;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;

/** The running web application starts its workers, and they pick up a queued job by themselves (ROADMAP P6.1). */
@SpringBootTest(properties = "triage.jobs.enabled=true")
@Import({TestcontainersConfiguration.class, JobSchedulingTests.HandlerConfiguration.class})
@DirtiesContext // closes this context after the test, so its workers don't keep polling in the test context cache
class JobSchedulingTests {

    private final JobStore store;

    private final RecordingHandler handler;

    JobSchedulingTests(@Autowired JobStore store, @Autowired RecordingHandler handler) {
        this.store = store;
        this.handler = handler;
    }

    @Test
    void theWorkersRunAQueuedJobWithoutBeingAsked() throws InterruptedException {
        store.enqueue("TEST", "{\"n\": 1}", "test:1", Instant.now());

        assertThat(handler.ran.await(10, TimeUnit.SECONDS)).isTrue(); // the scheduler polls every second
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class HandlerConfiguration {

        @Bean
        RecordingHandler recordingHandler() {
            return new RecordingHandler();
        }
    }

    /** Counts down once it has run a job. */
    static final class RecordingHandler implements JobHandler {

        private final CountDownLatch ran = new CountDownLatch(1);

        @Override
        public String type() {
            return "TEST";
        }

        @Override
        public void handle(Job job) {
            ran.countDown();
        }
    }
}
