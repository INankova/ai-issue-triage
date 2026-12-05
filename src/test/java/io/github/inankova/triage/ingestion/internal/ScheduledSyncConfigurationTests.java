package io.github.inankova.triage.ingestion.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.jobs.JobQueue;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

/**
 * When the scheduled sync exists (ROADMAP P6.6): only in the web application, and only when it is switched on. The cron
 * expression is "-", Spring's "never", so no tick fires during these tests.
 */
class ScheduledSyncConfigurationTests {

    private final WebApplicationContextRunner webApplication = new WebApplicationContextRunner()
            .withUserConfiguration(ScheduledSyncConfiguration.class)
            .withBean(JobQueue.class, () -> mock(JobQueue.class))
            .withBean(IssueRepository.class, () -> mock(IssueRepository.class))
            .withBean(SyncProperties.class, () -> new SyncProperties(List.of("spring-projects/spring-boot")))
            .withBean(Clock.class, Clock::systemUTC)
            .withPropertyValues("triage.sync.cron=-");

    @Test
    void isOffByDefault() {
        webApplication.run(context -> assertThat(context).doesNotHaveBean(ScheduledSync.class));
    }

    @Test
    void startsInTheWebApplicationWhenSwitchedOn() {
        webApplication
                .withPropertyValues("triage.sync.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(ScheduledSync.class));
    }

    @Test
    void staysOffInACommandWithoutAWebServer() {
        // A command such as the import runs without a web server and exits; it has no business queueing syncs.
        new ApplicationContextRunner()
                .withUserConfiguration(ScheduledSyncConfiguration.class)
                .withPropertyValues("triage.sync.enabled=true")
                .run(context -> assertThat(context).doesNotHaveBean(ScheduledSync.class));
    }
}
