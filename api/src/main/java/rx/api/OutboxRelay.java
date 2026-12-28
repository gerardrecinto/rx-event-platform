package rx.api;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import rx.common.Events;

@Component
class OutboxRelay {
    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository outbox;
    private final KafkaTemplate<String, String> kafka;

    OutboxRelay(OutboxRepository outbox, KafkaTemplate<String, String> kafka) {
        this.outbox = outbox;
        this.kafka = kafka;
    }

    /**
     * At-least-once: a row is marked only after the broker acknowledges it. A crash in between
     * republishes, so every consumer is idempotent. A broker outage leaves rows for the next run.
     */
    @Scheduled(fixedDelayString = "${rx.outbox.delay:500ms}")
    @Transactional
    public void publish() {
        for (OutboxMessage m : outbox.lockUnpublished()) {
            var record = new ProducerRecord<>(m.getTopic(), m.getMessageKey(), m.getPayload());
            if (m.getCorrelationId() != null) {
                record.headers().add(Events.CORRELATION_HEADER,
                        m.getCorrelationId().getBytes(StandardCharsets.UTF_8));
            }
            try {
                kafka.send(record).get(10, TimeUnit.SECONDS);
                m.markPublished();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("outbox publish failed, will retry: {}", e.toString());
                return;
            }
        }
    }
}
