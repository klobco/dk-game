package dk.game.village;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VillageRepository extends JpaRepository<Village, Long> {

    boolean existsByWorldIdAndXAndY(long worldId, int x, int y);

    long countByWorldId(long worldId);

    List<Village> findByPlayerIdOrderByIdAsc(long playerId);
}
