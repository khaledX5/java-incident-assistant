package io.github.khaledx5.incidentassistant.observability;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationPredicate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.observation.ServerRequestObservationContext;

/** Keeps the noise out of traces and metrics. */
@Configuration(proxyBeanMethods = false)
class ObservabilityConfiguration {

    private static final String ACTUATOR = "/actuator";

    /** Health checks and Prometheus call every few seconds and would bury the traces of real alerts. */
    @Bean
    ObservationPredicate ignoreActuatorRequests() {
        return (name, context) -> !isActuatorRequest(context);
    }

    private static boolean isActuatorRequest(Observation.Context context) {
        return context instanceof ServerRequestObservationContext request
                && request.getCarrier().getRequestURI().startsWith(ACTUATOR);
    }
}
