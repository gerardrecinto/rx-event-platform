package rx.api;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "prescription")
public class Prescription {
    public enum Status { PENDING, APPROVED, REJECTED }

    @Id private UUID id;
    private String idempotencyKey;
    private String memberId;
    private String ndc;
    private int quantity;
    private int daysSupply;
    @Enumerated(EnumType.STRING) private Status status;
    private String reason;
    private Instant createdAt;
    private Instant updatedAt;
    @Version private Long version;

    protected Prescription() {}

    Prescription(String idempotencyKey, String memberId, String ndc, int quantity, int daysSupply) {
        this.id = UUID.randomUUID();
        this.idempotencyKey = idempotencyKey;
        this.memberId = memberId;
        this.ndc = ndc;
        this.quantity = quantity;
        this.daysSupply = daysSupply;
        this.status = Status.PENDING;
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        this.updatedAt = createdAt;
    }

    /** Only a PENDING prescription can be decided, so a redelivered decision is a no-op. */
    boolean decide(boolean approved, String reason) {
        if (status != Status.PENDING) return false;
        this.status = approved ? Status.APPROVED : Status.REJECTED;
        this.reason = reason;
        this.updatedAt = Instant.now();
        return true;
    }

    boolean sameRequest(String memberId, String ndc, int quantity, int daysSupply) {
        return this.memberId.equals(memberId) && this.ndc.equals(ndc)
                && this.quantity == quantity && this.daysSupply == daysSupply;
    }

    public UUID getId() { return id; }
    public String getMemberId() { return memberId; }
    public String getNdc() { return ndc; }
    public int getQuantity() { return quantity; }
    public int getDaysSupply() { return daysSupply; }
    public Status getStatus() { return status; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
