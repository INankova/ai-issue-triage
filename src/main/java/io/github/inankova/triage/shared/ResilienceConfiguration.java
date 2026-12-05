package io.github.inankova.triage.shared;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** One set of Resilience4j registries for the whole app, publishing to the app's metrics (P6.5). */
@Configuration(proxyBeanMethods = false)
public class ResilienceConfiguration {

    @Bean
    ResilienceRegistries resilienceRegistries(MeterRegistry meters) {
        return ResilienceRegistries.publishingTo(meters);
    }
}
