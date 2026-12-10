package dk.game.village;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface VillageRepository extends JpaRepository<Village, Long> {

    boolean existsByWorldIdAndXAndY(long worldId, int x, int y);

    Optional<Village> findByWorldIdAndXAndY(long worldId, int x, int y);

    long countByWorldId(long worldId);

    long countByWorldIdAndPlayerIdIsNotNull(long worldId);

    List<Village> findByPlayerIdOrderByIdAsc(long playerId);

    /** Locks the village row until the transaction ends, so two changes to one village never interleave. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Village v where v.id = ?1")
    Optional<Village> findByIdForUpdate(long id);
}
