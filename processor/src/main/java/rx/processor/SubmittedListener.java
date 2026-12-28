package rx.processor;

import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import rx.common.Events;
import rx.common.Redact;
import tools.jackson.databind.ObjectMapper;

@Component
class SubmittedListener {
    private static final Logger log = LoggerFactory.getLogger(SubmittedListener.class);

    private final EligibilityService eligibility;
    private final AuditRepository audit;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final MeterRegistry meters;

    SubmittedListener(EligibilityService eligibility, AuditRepository audit,
                      KafkaTemplate<String, String> kafka, ObjectMapper json, MeterRegistry meters) {
        this.eligibility = eligibility;
        this.audit = audit;
        this.kafka = kafka;
        this.json = json;
        this.meters = meters;
    }

    /** Audit first, then publish. A failure at either step redelivers, and both steps are idempotent. */
    @KafkaListener(topics = Events.SUBMITTED, groupId = "rx-processor")
    void on(String payload,
            @Header(name = Events.CORRELATION_HEADER, required = false) byte[] correlation) throws Exception {
        String cid = correlation == null ? "" : new String(correlation, StandardCharsets.UTF_8);
        MDC.put("correlationId", cid);
        try {
            var claim = json.readValue(payload, Events.Submitted.class);
            var decision = eligibility.decide(claim);
            String outcome = decision.approved() ? "APPROVED" : "REJECTED";
            audit.save(new AuditEntry(claim.eventId().toString(), claim.prescriptionId().toString(),
                    Redact.memberId(claim.memberId()), outcome, decision.reason(), cid, Instant.now()));
            var out = new ProducerRecord<>(Events.DECIDED, claim.prescriptionId().toString(),
                    json.writeValueAsString(decision));
            out.headers().add(Events.CORRELATION_HEADER, cid.getBytes(StandardCharsets.UTF_8));
            kafka.send(out).get(10, TimeUnit.SECONDS);
            meters.counter("rx.processed", "outcome", outcome).increment();
            log.info("claim decided id={} outcome={} reason={}",
                    claim.prescriptionId(), outcome, decision.reason());
        } finally {
            MDC.remove("correlationId");
        }
    }
}
