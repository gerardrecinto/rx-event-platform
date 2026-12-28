package rx.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

class OutboxRelayTest {
    @Test
    @SuppressWarnings("unchecked")
    void keepsTheRowWhenTheBrokerIsDownAndSendsItLater() {
        OutboxRepository repo = mock(OutboxRepository.class);
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        var message = new OutboxMessage(UUID.randomUUID(), "rx.submitted.v1", "k", "{}", "c1");
        when(repo.lockUnpublished()).thenReturn(List.of(message));
        when(kafka.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker down")))
                .thenReturn(CompletableFuture.completedFuture(null));
        var relay = new OutboxRelay(repo, kafka);

        relay.publish();
        assertThat(message.getPublishedAt()).isNull();
        relay.publish();
        assertThat(message.getPublishedAt()).isNotNull();
    }
}
