package dk.game.report;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportRepository extends JpaRepository<Report, Long> {

    List<Report> findByPlayerIdOrderByHappenedAtDescIdDesc(long playerId, Pageable page);

    long countByPlayerIdAndReadFalse(long playerId);
}
