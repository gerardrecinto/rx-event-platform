package rx.api;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface OutboxRepository extends JpaRepository<OutboxMessage, UUID> {
    /** SKIP LOCKED lets several API replicas drain the outbox without publishing the same row twice. */
    @Query(value = """
            select * from outbox where published_at is null
            order by created_at limit 100 for update skip locked
            """, nativeQuery = true)
    List<OutboxMessage> lockUnpublished();
}
