package io.github.inankova.triage.ingestion.internal;

import io.github.inankova.triage.issues.IssueRepository;
import io.github.inankova.triage.jobs.JobQueue;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Starts the scheduled sync in the web application, when {@code triage.sync.enabled} is true (ROADMAP P6.6). It is off
 * by default, because it calls the real GitHub API and every changed issue it finds queues work for the model. The
 * command profiles run without a web server and never start it.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnBooleanProperty(name = "triage.sync.enabled")
class ScheduledSyncConfiguration {

    @Bean
    ScheduledSync scheduledSync(JobQueue queue, IssueRepository issues, SyncProperties properties, Clock clock) {
        return new ScheduledSync(queue, issues, properties, clock);
    }
}
