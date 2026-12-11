package dk.game.report;

import com.fasterxml.jackson.annotation.JsonRawValue;
import dk.game.account.AccountPrincipal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    public record ReportView(long id, String kind, Instant happenedAt, boolean read, @JsonRawValue String data,
                             String forwardedBy, Set<String> hidden, boolean important) {
        static ReportView of(Report r) {
            return new ReportView(r.getId(), r.getKind(), r.getHappenedAt(), r.isRead(), r.getData(),
                    r.getForwardedBy(), ReportHiding.fromColumn(r.getHidden()), r.isImportant());
        }
    }

    public record PublicReportView(String kind, Instant happenedAt, @JsonRawValue String data, Set<String> hidden) {
    }

    /** {@code hide}: parts to leave out, see {@code ReportHiding}. */
    public record ShareRequest(List<String> hide) {
    }

    public record ShareView(String token) {
    }

    public record ForwardRequest(String playerName, List<String> hide) {
    }

    public record ImportantRequest(boolean important) {
    }

    @PutMapping("/api/reports/{reportId}/important")
    public ReportView important(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long reportId,
                                @RequestBody ImportantRequest body) {
        return ReportView.of(reportService.markImportant(principal.accountId(), reportId, body.important()));
    }

    @PostMapping("/api/reports/{reportId}/share")
    public ShareView share(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long reportId,
                           @RequestBody ShareRequest body) {
        return new ShareView(reportService.share(principal.accountId(), reportId, body.hide()));
    }

    @PostMapping("/api/reports/{reportId}/forward")
    public void forward(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long reportId,
                        @RequestBody ForwardRequest body) {
        reportService.forward(principal.accountId(), reportId, body.playerName(), body.hide());
    }

    /** Public: anyone with the link may read it, without logging in. */
    @GetMapping("/api/public/reports/{token}")
    public PublicReportView publicReport(@PathVariable String token) {
        ReportService.PublicReport r = reportService.publicReport(token);
        return new PublicReportView(r.kind(), r.happenedAt(), r.data(), r.hidden());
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
