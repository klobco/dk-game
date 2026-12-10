package dk.game.army;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MovementRepository extends JpaRepository<Movement, Long> {

    List<Movement> findByToVillageIdAndArrivesAtLessThanEqualOrderByArrivesAtAscIdAsc(long toVillageId, Instant at);

    List<Movement> findByHomeVillageIdOrderByArrivesAtAscIdAsc(long homeVillageId);

    List<Movement> findByToVillageIdAndHomeVillageIdNotOrderByArrivesAtAscIdAsc(long toVillageId, long homeVillageId);
}
