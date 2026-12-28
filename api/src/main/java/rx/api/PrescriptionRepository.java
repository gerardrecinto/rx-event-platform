package rx.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PrescriptionRepository extends JpaRepository<Prescription, UUID> {
    Optional<Prescription> findByIdempotencyKey(String key);

    // Empty strings mean "no filter": typed parameters keep the PostgreSQL planner happy.
    @Query("""
            select p from Prescription p
            where (:status is null or p.status = :status)
              and (:q = '' or lower(p.memberId) like concat(:q, '%') or p.ndc like concat(:q, '%'))
            """)
    Page<Prescription> search(Prescription.Status status, String q, Pageable page);

    interface StatusCount {
        Prescription.Status getStatus();
        long getTotal();
    }

    @Query("select p.status as status, count(p) as total from Prescription p group by p.status")
    List<StatusCount> countByStatus();
}
