package rx.api;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import rx.common.Redact;

@RestController
@RequestMapping("/api/v1/prescriptions")
@SecurityRequirement(name = "bearer")
class PrescriptionController {
    record NewPrescription(
            @Pattern(regexp = "SYN-\\d{6}", message = "synthetic ids only: SYN- and 6 digits") String memberId,
            @Pattern(regexp = "\\d{11}", message = "NDC is 11 digits") String ndc,
            @Min(1) @Max(1000) int quantity,
            @Min(1) @Max(365) int daysSupply) {}

    record View(UUID id, String member, String ndc, int quantity, int daysSupply,
                Prescription.Status status, String reason, Instant createdAt, Instant updatedAt) {
        static View of(Prescription p) {
            return new View(p.getId(), Redact.memberId(p.getMemberId()), p.getNdc(), p.getQuantity(),
                    p.getDaysSupply(), p.getStatus(), p.getReason(), p.getCreatedAt(), p.getUpdatedAt());
        }
    }

    record PageView(List<View> items, int page, int size, long total) {}

    private final PrescriptionService service;
    private final PrescriptionRepository repository;

    PrescriptionController(PrescriptionService service, PrescriptionRepository repository) {
        this.service = service;
        this.repository = repository;
    }

    @PostMapping
    @ApiResponse(responseCode = "201", description = "Accepted, decision pending")
    @ApiResponse(responseCode = "200", description = "Replay of an earlier request with this key")
    @ApiResponse(responseCode = "400", description = "Validation failed")
    @ApiResponse(responseCode = "409", description = "Key already used with a different request")
    ResponseEntity<View> submit(@RequestHeader("Idempotency-Key") @Size(min = 8, max = 64) String key,
                                @Valid @RequestBody NewPrescription body) {
        var result = service.submit(key, body.memberId(), body.ndc(), body.quantity(), body.daysSupply());
        var view = View.of(result.prescription());
        return result.replayed()
                ? ResponseEntity.ok(view)
                : ResponseEntity.created(URI.create("/api/v1/prescriptions/" + view.id())).body(view);
    }

    @GetMapping
    PageView list(@RequestParam(required = false) Prescription.Status status,
                  @RequestParam(defaultValue = "") @Size(max = 20) String q,
                  @RequestParam(defaultValue = "0") @Min(0) int page,
                  @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        // Wildcards are stripped so a search term cannot widen itself.
        var term = q.trim().toLowerCase().replaceAll("[%_\\\\]", "");
        var result = repository.search(status, term,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        return new PageView(result.map(View::of).getContent(), page, size, result.getTotalElements());
    }

    @GetMapping("/stats")
    Map<Prescription.Status, Long> stats() {
        var out = new LinkedHashMap<Prescription.Status, Long>();
        for (var s : Prescription.Status.values()) out.put(s, 0L);
        repository.countByStatus().forEach(c -> out.put(c.getStatus(), c.getTotal()));
        return out;
    }

    @GetMapping("/{id}")
    View get(@PathVariable UUID id) {
        return repository.findById(id).map(View::of)
                .orElseThrow(() -> new ErrorResponseException(HttpStatus.NOT_FOUND));
    }

    @ExceptionHandler(PrescriptionService.IdempotencyConflict.class)
    ProblemDetail conflict() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Idempotency-Key was already used with a different request");
    }
}
