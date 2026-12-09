package dk.game.village;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecruitOrderRepository extends JpaRepository<RecruitOrder, Long> {

    List<RecruitOrder> findByVillageIdOrderByFinishesAtAscIdAsc(long villageId);
}
