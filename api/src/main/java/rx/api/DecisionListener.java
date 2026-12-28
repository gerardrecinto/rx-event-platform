package rx.api;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import rx.common.Events;
import tools.jackson.databind.ObjectMapper;

@Component
class DecisionListener {
    private final PrescriptionRepository prescriptions;
    private final ObjectMapper json;
    private final MeterRegistry meters;

    DecisionListener(PrescriptionRepository prescriptions, ObjectMapper json, MeterRegistry meters) {
        this.prescriptions = prescriptions;
        this.json = json;
        this.meters = meters;
    }

    @KafkaListener(topics = Events.DECIDED, groupId = "rx-api")
    @Transactional
    public void on(String payload) {
        var d = json.readValue(payload, Events.Decided.class);
        prescriptions.findById(d.prescriptionId())
                .filter(p -> p.decide(d.approved(), d.reason()))
                .ifPresent(p -> meters.counter("rx.decided",
                        "outcome", p.getStatus().name()).increment());
    }
}
