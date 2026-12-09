package dk.game.report;

import com.fasterxml.jackson.annotation.JsonRawValue;
import dk.game.account.AccountPrincipal;
import java.time.Instant;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    /** {@code data} is the JSON the server stored when the report was written. */
    public record ReportView(long id, String kind, Instant happenedAt, boolean read, @JsonRawValue String data) {
        static ReportView of(Report r) {
            return new ReportView(r.getId(), r.getKind(), r.getHappenedAt(), r.isRead(), r.getData());
        }
    }

    @GetMapping("/api/worlds/{worldId}/reports")
    public List<ReportView> list(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long worldId) {
        return reportService.list(principal.accountId(), worldId).stream().map(ReportView::of).toList();
    }

    @GetMapping("/api/reports/{reportId}")
    public ReportView open(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long reportId) {
        return ReportView.of(reportService.open(principal.accountId(), reportId));
    }
}
