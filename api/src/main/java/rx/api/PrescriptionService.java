package rx.api;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import rx.common.Events;
import rx.common.Redact;
import tools.jackson.databind.ObjectMapper;

@Service
class PrescriptionService {
    private static final Logger log = LoggerFactory.getLogger(PrescriptionService.class);

    record Submission(Prescription prescription, boolean replayed) {}

    static class IdempotencyConflict extends RuntimeException {}

    private final PrescriptionRepository prescriptions;
    private final OutboxRepository outbox;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final MeterRegistry meters;

    PrescriptionService(PrescriptionRepository prescriptions, OutboxRepository outbox,
                        TransactionTemplate tx, ObjectMapper json, MeterRegistry meters) {
        this.prescriptions = prescriptions;
        this.outbox = outbox;
        this.tx = tx;
        this.json = json;
        this.meters = meters;
    }

    /** The row and its event commit together (transactional outbox). */
    Submission submit(String key, String memberId, String ndc, int quantity, int daysSupply) {
        Optional<Prescription> existing = prescriptions.findByIdempotencyKey(key);
        if (existing.isPresent()) return replay(existing.get(), memberId, ndc, quantity, daysSupply);
        try {
            Prescription saved = tx.execute(status -> {
                Prescription p = prescriptions.saveAndFlush(
                        new Prescription(key, memberId, ndc, quantity, daysSupply));
                var event = new Events.Submitted(UUID.randomUUID(), p.getId(), memberId, ndc,
                        quantity, daysSupply, p.getCreatedAt());
                outbox.save(new OutboxMessage(event.eventId(), Events.SUBMITTED, p.getId().toString(),
                        json.writeValueAsString(event), MDC.get("correlationId")));
                return p;
            });
            meters.counter("rx.submitted").increment();
            log.info("prescription accepted id={} member={}", saved.getId(), Redact.memberId(memberId));
            return new Submission(saved, false);
        } catch (DataIntegrityViolationException race) {
            // A concurrent request with the same key won the unique constraint.
            Prescription winner = prescriptions.findByIdempotencyKey(key).orElseThrow(() -> race);
            return replay(winner, memberId, ndc, quantity, daysSupply);
        }
    }

    private Submission replay(Prescription p, String memberId, String ndc, int quantity, int daysSupply) {
        if (!p.sameRequest(memberId, ndc, quantity, daysSupply)) throw new IdempotencyConflict();
        return new Submission(p, true);
    }
}
