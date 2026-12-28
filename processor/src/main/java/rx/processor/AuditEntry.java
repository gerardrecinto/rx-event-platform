package rx.processor;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

/** One document per source event: the event id is the key, which makes writes idempotent. */
@Document("audit")
@CompoundIndex(name = "by_prescription", def = "{'prescriptionId': 1, 'recordedAt': 1}")
record AuditEntry(@Id String eventId, String prescriptionId, String member, String outcome,
                  String reason, String correlationId, Instant recordedAt) {}
