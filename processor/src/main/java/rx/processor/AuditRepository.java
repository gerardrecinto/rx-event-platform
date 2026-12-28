package rx.processor;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

interface AuditRepository extends MongoRepository<AuditEntry, String> {
    List<AuditEntry> findByPrescriptionIdOrderByRecordedAt(String prescriptionId);
}
