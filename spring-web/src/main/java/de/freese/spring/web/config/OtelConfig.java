package de.freese.spring.web.config;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;

import io.micrometer.observation.ObservationPredicate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.observation.ServerRequestObservationContext;

/**
 * @author Thomas Freese
 * @since 10.12.26
 */
@Configuration
public class OtelConfig {
    // @Bean
    // MetricExporter loggingMetricExporter() {
    //     return OtlpJsonLoggingMetricExporter.create();
    // }

    // /**
    //  * Schreibt je ResourceSpans eine JSON-Zeile ins Log.
    //  */
    // @Bean
    // SpanExporter loggingSpanExporter() {
    //     return OtlpJsonLoggingSpanExporter.create();
    // }

    @Bean
    ObservationPredicate skipTelemetryForPaths() {
        return (observationName, context) -> {
            if (context instanceof final ServerRequestObservationContext serverContext) {
                final String uri = Optional.ofNullable(serverContext.getCarrier()).map(HttpServletRequest::getRequestURI).orElse(null);

                // Nicht beobachten => keine Metrics + keine Traces
                return uri == null || (!uri.contains("/metrics") && !uri.contains("/trace") && !uri.contains("/actuator"));
            }

            return true;
        };
    }
}