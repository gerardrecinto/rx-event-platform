package rx.common;

import java.time.Instant;
import java.util.UUID;

/**
 * Kafka contracts. The topic carries the major version: fields may be added (consumers ignore
 * unknown ones), anything else goes to a new topic.
 */
public final class Events {
    public static final String SUBMITTED = "rx.submitted.v1";
    public static final String DECIDED = "rx.decided.v1";
    public static final String CORRELATION_HEADER = "X-Correlation-ID";

    public record Submitted(UUID eventId, UUID prescriptionId, String memberId, String ndc,
                            int quantity, int daysSupply, Instant occurredAt) {}

    public record Decided(UUID eventId, UUID prescriptionId, boolean approved, String reason,
                          Instant occurredAt) {}

    private Events() {}
}
