package de.freese.spring.web.config;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * @author Thomas Freese
 * @since 10.12.26
 */
@Configuration
public class MetricConfig {
    @Component
    @Order(Ordered.LOWEST_PRECEDENCE)
    static class TrackedPageRequestMetricFilter extends OncePerRequestFilter {
        private static final Set<String> TRACKED_URLS = Set.of(
                "/demo.xhtml",
                "/index.xhtml",
                "/jakarta.faces.resource"
        );

        private final Map<String, Counter> counters = new ConcurrentHashMap<>();
        private final MeterRegistry meterRegistry;

        TrackedPageRequestMetricFilter(final MeterRegistry meterRegistry) {
            super();

            this.meterRegistry = meterRegistry;
        }

        @Override
        protected void doFilterInternal(final HttpServletRequest request, final HttpServletResponse response,
                                        final FilterChain filterChain) throws ServletException, IOException {
            final String requestUri = request.getRequestURI();
            final String contextPath = request.getContextPath();
            final String path = requestUri != null && contextPath != null && requestUri.startsWith(contextPath)
                    ? requestUri.substring(contextPath.length())
                    : requestUri;

            if (path != null && TRACKED_URLS.stream().anyMatch(path::startsWith)) {
                counters.computeIfAbsent(path, this::createCounter).increment();
            }

            filterChain.doFilter(request, response);
        }

        private Counter createCounter(final String path) {
            return Counter.builder("my.web.page.requests")
                    .description("Anzahl der Aufrufe getrackter Seiten")
                    .tag("page", path)
                    .register(meterRegistry);
        }
    }

    // @Bean
    // MeterBinder executorMetricsBinder(final ExecutorService executorService, final ScheduledExecutorService scheduledExecutorService) {
    //     return registry -> {
    //         ExecutorServiceMetrics.monitor(registry, executorService, "executorService");
    //         ExecutorServiceMetrics.monitor(registry, scheduledExecutorService, "scheduledExecutorService");
    //     };
    // }
}
