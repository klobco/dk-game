package dk.game.village;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BuildOrderRepository extends JpaRepository<BuildOrder, Long> {

    List<BuildOrder> findByVillageIdOrderByFinishesAtAscIdAsc(long villageId);
}
