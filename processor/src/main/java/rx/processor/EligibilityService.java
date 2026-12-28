package rx.processor;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import rx.common.Events;

@Service
class EligibilityService {
    private final List<EligibilityRule> rules;

    EligibilityService(List<EligibilityRule> rules) {
        this.rules = rules;
    }

    /** Deterministic, including the event id, so a redelivery yields the identical decision. */
    Events.Decided decide(Events.Submitted claim) {
        Optional<String> reason = rules.stream().map(r -> r.reject(claim)).flatMap(Optional::stream).findFirst();
        UUID id = UUID.nameUUIDFromBytes(("decision:" + claim.eventId()).getBytes(StandardCharsets.UTF_8));
        return new Events.Decided(id, claim.prescriptionId(), reason.isEmpty(),
                reason.orElse("ELIGIBLE"), claim.occurredAt());
    }
}
