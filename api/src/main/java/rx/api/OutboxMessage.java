package rx.api;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox")
public class OutboxMessage {
    @Id private UUID id;
    private String topic;
    private String messageKey;
    private String payload;
    private String correlationId;
    private Instant createdAt;
    private Instant publishedAt;

    protected OutboxMessage() {}

    OutboxMessage(UUID id, String topic, String messageKey, String payload, String correlationId) {
        this.id = id;
        this.topic = topic;
        this.messageKey = messageKey;
        this.payload = payload;
        this.correlationId = correlationId;
        this.createdAt = Instant.now();
    }

    void markPublished() { this.publishedAt = Instant.now(); }

    public String getTopic() { return topic; }
    public String getMessageKey() { return messageKey; }
    public String getPayload() { return payload; }
    public String getCorrelationId() { return correlationId; }
    public Instant getPublishedAt() { return publishedAt; }
}
