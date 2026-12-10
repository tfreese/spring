package de.freese.spring.web.controller;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

import jakarta.servlet.http.HttpServletRequest;

import com.google.protobuf.InvalidProtocolBufferException;
import io.opentelemetry.proto.collector.metrics.v1.ExportMetricsServiceRequest;
import io.opentelemetry.proto.collector.metrics.v1.ExportMetricsServiceResponse;
import io.opentelemetry.proto.collector.trace.v1.ExportTraceServiceRequest;
import io.opentelemetry.proto.collector.trace.v1.ExportTraceServiceResponse;
import io.opentelemetry.proto.metrics.v1.ExponentialHistogramDataPoint;
import io.opentelemetry.proto.metrics.v1.HistogramDataPoint;
import io.opentelemetry.proto.metrics.v1.Metric;
import io.opentelemetry.proto.metrics.v1.NumberDataPoint;
import io.opentelemetry.proto.metrics.v1.ResourceMetrics;
import io.opentelemetry.proto.metrics.v1.ScopeMetrics;
import io.opentelemetry.proto.metrics.v1.SummaryDataPoint;
import io.opentelemetry.proto.trace.v1.ResourceSpans;
import io.opentelemetry.proto.trace.v1.ScopeSpans;
import io.opentelemetry.proto.trace.v1.Span;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Thomas Freese
 * @since 10.12.26
 */
@RestController
// @RequestMapping("/")
public class OtelReceiverController {
    private static final HexFormat HEX_FORMAT = HexFormat.of();
    private static final Logger LOGGER = LoggerFactory.getLogger(OtelReceiverController.class);

    private static byte[] decodeBody(final byte[] body, final HttpServletRequest httpRequest) {
        final String contentEncoding = httpRequest.getHeader(HttpHeaders.CONTENT_ENCODING);

        if (contentEncoding == null || contentEncoding.isBlank() || "identity".equalsIgnoreCase(contentEncoding)) {
            return body;
        }

        if (contentEncoding.toLowerCase(Locale.ROOT).contains("gzip")) {
            try (GZIPInputStream gzipInputStream = new GZIPInputStream(new ByteArrayInputStream(body))) {
                return gzipInputStream.readAllBytes();
            }
            catch (final IOException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid gzip payload", ex);
            }
        }

        throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported Content-Encoding: " + contentEncoding);
    }

    private static String exponentialHistogramValue(final ExponentialHistogramDataPoint dataPoint) {
        if (dataPoint.hasSum()) {
            return "count=" + dataPoint.getCount() + ", sum=" + dataPoint.getSum() + ", scale=" + dataPoint.getScale();
        }

        return "count=" + dataPoint.getCount() + ", scale=" + dataPoint.getScale();
    }

    private static String histogramValue(final HistogramDataPoint dataPoint) {
        if (dataPoint.hasSum()) {
            return "count=" + dataPoint.getCount() + ", sum=" + dataPoint.getSum();
        }

        return "count=" + dataPoint.getCount();
    }

    private static String metricValue(final Metric metric) {
        return switch (metric.getDataCase()) {
            case GAUGE -> metric.getGauge().getDataPointsCount() > 0 ? numberValue(metric.getGauge().getDataPoints(0)) : "N/A";
            case SUM -> metric.getSum().getDataPointsCount() > 0 ? numberValue(metric.getSum().getDataPoints(0)) : "N/A";
            case HISTOGRAM -> metric.getHistogram().getDataPointsCount() > 0 ? histogramValue(metric.getHistogram().getDataPoints(0)) : "N/A";
            case EXPONENTIAL_HISTOGRAM ->
                    metric.getExponentialHistogram().getDataPointsCount() > 0 ? exponentialHistogramValue(metric.getExponentialHistogram().getDataPoints(0)) : "N/A";
            case SUMMARY -> metric.getSummary().getDataPointsCount() > 0 ? summaryValue(metric.getSummary().getDataPoints(0)) : "N/A";
            case DATA_NOT_SET -> "N/A";
        };
    }

    private static String numberValue(final NumberDataPoint dataPoint) {
        return dataPoint.hasAsDouble() ? Double.toString(dataPoint.getAsDouble()) : Long.toString(dataPoint.getAsInt());
    }

    private static String summaryValue(final SummaryDataPoint dataPoint) {
        return "count=" + dataPoint.getCount() + ", sum=" + dataPoint.getSum() + ", quantiles=" + dataPoint.getQuantileValuesCount();
    }

    private static String toHex(final com.google.protobuf.ByteString bs) {
        return HEX_FORMAT.formatHex(bs.toByteArray());
    }

    private final JsonMapper jsonMapper;

    public OtelReceiverController() {
        super();

        this.jsonMapper = JsonMapper.builder()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
    }

    @PostMapping(value = "/v1/metrics", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> receiveMetricsJson(final HttpServletRequest httpRequest, @RequestBody final byte[] body) {
        final byte[] decodedBody = decodeBody(body, httpRequest);
        // Alternative: final String jsonPayload = new String(decodedBody, StandardCharsets.UTF_8);

        // 1. JSON in die offiziellen OpenTelemetry-Objekte parsen.
        final ExportMetricsServiceRequest.Builder builder = jsonMapper.readValue(decodedBody, ExportMetricsServiceRequest.Builder.class);
        final ExportMetricsServiceRequest request = builder.build();

        // 2. Metrics verarbeiten (hier beispielhaft Log-Ausgabe).
        logMetrics(request);

        // 3. Dem Sender Erfolg (200 OK) mit leerem JSON-Objekt signalisieren.
        final String responseJson = jsonMapper.writer().writeValueAsString(ExportMetricsServiceResponse.getDefaultInstance());
        return ResponseEntity.ok(responseJson);
    }

    @PostMapping(value = "/v1/metrics", consumes = MediaType.APPLICATION_PROTOBUF_VALUE, produces = MediaType.APPLICATION_PROTOBUF_VALUE)
    public ResponseEntity<byte[]> receiveMetricsProtoBuf(final HttpServletRequest httpRequest, @RequestBody final byte[] body) throws InvalidProtocolBufferException {
        // 1. Protobuf deserialisieren
        final ExportMetricsServiceRequest request = ExportMetricsServiceRequest.parseFrom(decodeBody(body, httpRequest));

        // 2. Ueber die Hierarchie iterieren: Resource > Scope > Metric
        logMetrics(request);

        // 3. Pflicht: leere ExportMetricsServiceResponse zurueckgeben (200 OK).
        return ResponseEntity.ok(ExportMetricsServiceResponse.getDefaultInstance().toByteArray());
    }

    @PostMapping(value = "/v1/traces", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> receiveTracesJson(final HttpServletRequest httpRequest, @RequestBody final byte[] body) {
        final byte[] decodedBody = decodeBody(body, httpRequest);
        // Alternative: final String jsonPayload = new String(decodedBody, StandardCharsets.UTF_8);

        // 1. JSON in die offiziellen OpenTelemetry-Objekte parsen.
        final ExportTraceServiceRequest.Builder builder = jsonMapper.readValue(decodedBody, ExportTraceServiceRequest.Builder.class);
        final ExportTraceServiceRequest request = builder.build();

        // 2. Spans verarbeiten (hier beispielhaft Log-Ausgabe).
        logTraces(request);

        // 3. Dem Sender Erfolg (200 OK) mit leerem JSON-Objekt signalisieren.
        final String responseJson = jsonMapper.writer().writeValueAsString(ExportTraceServiceResponse.getDefaultInstance());
        return ResponseEntity.ok(responseJson);
    }

    @PostMapping(value = "/v1/traces", consumes = MediaType.APPLICATION_PROTOBUF_VALUE, produces = MediaType.APPLICATION_PROTOBUF_VALUE)
    public ResponseEntity<byte[]> receiveTracesProtoBuf(final HttpServletRequest httpRequest, @RequestBody final byte[] body) throws InvalidProtocolBufferException {
        // 1. Protobuf deserialisieren
        final ExportTraceServiceRequest request = ExportTraceServiceRequest.parseFrom(decodeBody(body, httpRequest));

        // 2. Über die Hierarchie iterieren: Resource > Scope > Span
        logTraces(request);

        // 3. Pflicht: leere ExportTraceServiceResponse zurückgeben (200 OK).
        return ResponseEntity.ok(ExportTraceServiceResponse.getDefaultInstance().toByteArray());
    }

    private void logMetrics(final ExportMetricsServiceRequest request) {
        // Ueber die Hierarchie iterieren: Resource > Scope > Metric
        for (final ResourceMetrics resourceMetrics : request.getResourceMetricsList()) {
            for (final ScopeMetrics scopeMetrics : resourceMetrics.getScopeMetricsList()) {
                for (final Metric metric : scopeMetrics.getMetricsList().stream().sorted(Comparator.comparing(Metric::getName)).toList()) {
                    LOGGER.atInfo().log("metric: name={}, type={}, unit={}, description={}, value={}",
                            metric.getName(),
                            metric.getDataCase(),
                            metric.getUnit(),
                            metric.getDescription(),
                            metricValue(metric));
                }
            }
        }
    }

    private void logTraces(final ExportTraceServiceRequest request) {
        //  Über die Hierarchie iterieren: Resource > Scope > Span
        for (final ResourceSpans rs : request.getResourceSpansList()) {
            for (final ScopeSpans ss : rs.getScopeSpansList()) {
                for (final Span span : ss.getSpansList().stream().sorted(Comparator.comparing(Span::getName)).toList()) {
                    final String url = span.getAttributesList().stream()
                            .filter(attribute -> "http.url".equals(attribute.getKey()))
                            .map(attribute -> attribute.getValue().getStringValue())
                            .findFirst()
                            .orElse("N/A");

                    LOGGER.atInfo().log("trace: name={}, url={}, traceId={}, spanId={}, parent={}, durationMs={}",
                            span.getName(),
                            url,
                            toHex(span.getTraceId()),
                            toHex(span.getSpanId()),
                            toHex(span.getParentSpanId()),
                            (span.getEndTimeUnixNano() - span.getStartTimeUnixNano()) / 1_000_000L);
                }
            }
        }
    }
}
