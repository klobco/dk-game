package dk.game.event;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface GameEventRepository extends JpaRepository<GameEvent, Long> {

    /** Due events no other worker holds. SKIP LOCKED lets several workers run side by side without double work. */
    @Query(value = """
            SELECT * FROM events
            WHERE status = 'pending' AND due_at <= :now
            ORDER BY due_at, id
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<GameEvent> claimDue(Instant now, int limit);

    long countByStatus(String status);
}
