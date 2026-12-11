package dk.game.report;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportShareRepository extends JpaRepository<ReportShare, String> {

    List<ReportShare> findByReportIdAndHidden(long reportId, String hidden);
}
