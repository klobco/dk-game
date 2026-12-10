package dk.game.village;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResearchOrderRepository extends JpaRepository<ResearchOrder, Long> {

    List<ResearchOrder> findByVillageIdOrderByFinishesAtAscIdAsc(long villageId);
}
