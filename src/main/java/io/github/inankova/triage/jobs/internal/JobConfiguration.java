package io.github.inankova.triage.jobs.internal;

import io.github.inankova.triage.jobs.JobHandler;
import java.lang.management.ManagementFactory;
import java.time.Clock;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Starts the workers in the web application (ROADMAP P6.1). The command profiles, such as {@code eval}, run without a
 * web server and leave the queue alone; the tests turn the workers off with {@code triage.jobs.enabled: false}.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnBooleanProperty(name = "triage.jobs.enabled", matchIfMissing = true)
class JobConfiguration {

    @Bean
    JobDispatcher jobDispatcher(JobStore store, List<JobHandler> handlers, Clock clock) {
        // Spring passes every JobHandler bean of every module; an empty list while there are none.
        // The worker id is the JVM's name, such as "12345@my-laptop": which process claimed a job.
        String workerId = ManagementFactory.getRuntimeMXBean().getName();
        return new JobDispatcher(store, handlers, Backoff.withRandomJitter(), clock, workerId);
    }
}
