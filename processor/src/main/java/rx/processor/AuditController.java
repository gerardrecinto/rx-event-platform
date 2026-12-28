package rx.processor;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AuditController {
    private final AuditRepository audit;

    AuditController(AuditRepository audit) {
        this.audit = audit;
    }

    @GetMapping("/api/v1/audit/{prescriptionId}")
    List<AuditEntry> history(@PathVariable UUID prescriptionId) {
        return audit.findByPrescriptionIdOrderByRecordedAt(prescriptionId.toString());
    }
}
