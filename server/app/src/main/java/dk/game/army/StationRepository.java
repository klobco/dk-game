package dk.game.army;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StationRepository extends JpaRepository<Station, Long> {

    List<Station> findByHostVillageIdOrderByIdAsc(long hostVillageId);

    List<Station> findByHomeVillageIdOrderByIdAsc(long homeVillageId);

    Optional<Station> findByHostVillageIdAndHomeVillageId(long hostVillageId, long homeVillageId);
}
