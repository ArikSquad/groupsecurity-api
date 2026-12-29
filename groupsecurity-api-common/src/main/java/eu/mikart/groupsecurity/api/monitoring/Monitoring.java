package eu.mikart.groupsecurity.api.monitoring;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Host service for reporting plugin runtime metrics and structured error alerts.
 * <p>Implementations process samples and error reports asynchronously and enforce
 * bounds, deduplication, and cooldowns so callers can report safely from hot paths.
 */
public interface Monitoring {
    /** Maximum length of a plugin or component source identifier. */
    int MAX_SOURCE_LENGTH = 64;

    /** Maximum length of a metric name. */
    int MAX_METRIC_NAME_LENGTH = 96;

    /** Maximum length of a metric unit label. */
    int MAX_UNIT_LENGTH = 32;

    /** Maximum length of an error report title. */
    int MAX_TITLE_LENGTH = 160;

    /** Maximum length of an error report message. */
    int MAX_MESSAGE_LENGTH = 1000;

    /** Maximum length of an exception class name. */
    int MAX_ERROR_CLASS_LENGTH = 192;

    /** Maximum length of a reported stack trace. */
    int MAX_STACK_TRACE_LENGTH = 4000;

    /** Maximum number of entries in metric tags or error report context. */
    int MAX_TAGS = 16;

    /** Maximum length of a metric tag or error context key. */
    int MAX_TAG_KEY_LENGTH = 48;

    /** Maximum length of a metric tag or error context value. */
    int MAX_TAG_VALUE_LENGTH = 128;

    /**
     * Pattern for source identifiers and metric names. The first character must be a lowercase
     * ASCII letter or digit. Later characters may also include {@code .}, {@code _}, and {@code -}.
     */
    Pattern IDENTIFIER = Pattern.compile("[a-z0-9][a-z0-9._-]*");

    /**
     * Records a single numeric metric sample for host aggregation.
     *
     * @param sample validated metric sample
     */
    void recordMetric(@NotNull MetricSample sample);

    /**
     * Reports an error or operational warning for alerting and tracking.
     *
     * @param report validated error report
     */
    void reportError(@NotNull ErrorReport report);

    /** Alert severity for reported errors. */
    enum Severity {
        /** Degraded operation or recoverable failure. */
        WARNING,
        /** Severe failure affecting availability or data integrity. */
        CRITICAL
    }

    /**
     * Numeric telemetry sample emitted by a plugin.
     *
     * @param source plugin or component identifier (lowercase alphanumeric with {@code ._-})
     * @param name metric name (lowercase alphanumeric with {@code ._-})
     * @param value finite numeric measurement
     * @param unit optional unit label (for example {@code ms}, {@code bytes}, {@code players})
     * @param tags optional bounded metadata tags
     * @param timestamp sample timestamp
     */
    record MetricSample(
        String source,
        String name,
        double value,
        @Nullable String unit,
        Map<String, String> tags,
        Instant timestamp
    ) {
        /**
         * Validates a metric sample.
         *
         * @throws IllegalArgumentException if any field is invalid or out of bounds
         */
        public MetricSample {
            source = requireIdentifier(source, "source", MAX_SOURCE_LENGTH);
            name = requireIdentifier(name, "name", MAX_METRIC_NAME_LENGTH);
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException("Metric value must be finite");
            }
            unit = optionalText(unit, "unit", MAX_UNIT_LENGTH);
            tags = copyBoundedMap(tags, "tags");
            timestamp = Objects.requireNonNull(timestamp, "timestamp");
        }

        /**
         * Creates a metric sample stamped with the current instant.
         *
         * @param source plugin or component identifier
         * @param name metric name
         * @param value finite numeric measurement
         * @param unit optional unit label
         * @return validated metric sample
         */
        public static MetricSample of(String source, String name, double value, @Nullable String unit) {
            return new MetricSample(source, name, value, unit, Map.of(), Instant.now());
        }

        /**
         * Creates a tagged metric sample stamped with the current instant.
         *
         * @param source plugin or component identifier
         * @param name metric name
         * @param value finite numeric measurement
         * @param unit optional unit label
         * @param tags metadata tags
         * @return validated metric sample
         */
        public static MetricSample of(
            String source, String name, double value, @Nullable String unit, Map<String, String> tags
        ) {
            return new MetricSample(source, name, value, unit, tags, Instant.now());
        }
    }

    /**
     * Structured error report dispatched to GroupSecurity's alerting pipeline.
     *
     * @param source plugin or component identifier (lowercase alphanumeric with {@code ._-})
     * @param severity alert severity
     * @param title short human-readable summary used for deduplication and alert titles
     * @param message detailed error message
     * @param errorClass optional exception class name
     * @param stackTrace optional truncated stack trace
     * @param context optional bounded key-value context
     * @param timestamp error occurrence timestamp
     */
    record ErrorReport(
        String source,
        Severity severity,
        String title,
        String message,
        @Nullable String errorClass,
        @Nullable String stackTrace,
        Map<String, String> context,
        Instant timestamp
    ) {
        /**
         * Validates an error report.
         *
         * @throws IllegalArgumentException if any field is invalid or out of bounds
         */
        public ErrorReport {
            source = requireIdentifier(source, "source", MAX_SOURCE_LENGTH);
            severity = Objects.requireNonNull(severity, "severity");
            title = requireText(title, "title", MAX_TITLE_LENGTH);
            message = requireText(message, "message", MAX_MESSAGE_LENGTH);
            errorClass = optionalText(errorClass, "errorClass", MAX_ERROR_CLASS_LENGTH);
            stackTrace = optionalText(stackTrace, "stackTrace", MAX_STACK_TRACE_LENGTH);
            context = copyBoundedMap(context, "context");
            timestamp = Objects.requireNonNull(timestamp, "timestamp");
        }

        /**
         * Builds an error report from a throwable, safely bounding message and stack trace length.
         *
         * @param source plugin or component identifier
         * @param severity alert severity
         * @param title short human-readable summary
         * @param throwable captured exception or error
         * @return validated error report
         */
        public static ErrorReport fromThrowable(
            String source, Severity severity, String title, Throwable throwable
        ) {
            return fromThrowable(source, severity, title, throwable, Map.of());
        }

        /**
         * Builds an error report from a throwable with extra context tags.
         *
         * @param source plugin or component identifier
         * @param severity alert severity
         * @param title short human-readable summary
         * @param throwable captured exception or error
         * @param context bounded key-value context
         * @return validated error report
         */
        public static ErrorReport fromThrowable(
            String source,
            Severity severity,
            String title,
            Throwable throwable,
            Map<String, String> context
        ) {
            Objects.requireNonNull(throwable, "throwable");
            String rawMessage = throwable.getMessage();
            String safeMessage = (rawMessage == null || rawMessage.isBlank())
                ? throwable.getClass().getSimpleName()
                : truncate(rawMessage.trim(), MAX_MESSAGE_LENGTH);
            StringWriter buffer = new StringWriter();
            throwable.printStackTrace(new PrintWriter(buffer));
            return new ErrorReport(
                source,
                severity,
                truncate(title, MAX_TITLE_LENGTH),
                safeMessage,
                truncate(throwable.getClass().getName(), MAX_ERROR_CLASS_LENGTH),
                truncate(buffer.toString(), MAX_STACK_TRACE_LENGTH),
                context,
                Instant.now()
            );
        }
    }

    private static String requireIdentifier(String value, String field, int maxLength) {
        String normalized = requireText(value, field, maxLength);
        if (!IDENTIFIER.matcher(normalized).matches()) {
            throw new IllegalArgumentException(field + " must match " + IDENTIFIER.pattern());
        }
        return normalized;
    }

    private static String requireText(String value, String field, int maxLength) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(field + " exceeds " + maxLength + " characters");
        }
        return normalized;
    }

    private static @Nullable String optionalText(@Nullable String value, String field, int maxLength) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(field + " exceeds " + maxLength + " characters");
        }
        return normalized;
    }

    private static Map<String, String> copyBoundedMap(Map<String, String> input, String field) {
        Objects.requireNonNull(input, field);
        if (input.size() > MAX_TAGS) {
            throw new IllegalArgumentException(field + " exceeds " + MAX_TAGS + " entries");
        }
        if (input.isEmpty()) {
            return Map.of();
        }
        var copy = new LinkedHashMap<String, String>(input.size());
        for (var entry : input.entrySet()) {
            String key = requireText(entry.getKey(), field + " key", MAX_TAG_KEY_LENGTH);
            String value = requireText(entry.getValue(), field + " value", MAX_TAG_VALUE_LENGTH);
            copy.put(key, value);
        }
        return Map.copyOf(copy);
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
