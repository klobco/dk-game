package dk.game.report;

import dk.game.common.GameException;
import dk.game.world.Player;
import dk.game.world.PlayerRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Set;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
public class ReportService {

    public static final int PAGE_SIZE = 50;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final ReportRepository reports;
    private final ReportShareRepository shares;
    private final PlayerRepository players;
    private final JsonMapper json;
    private final Clock clock;

    public ReportService(ReportRepository reports, ReportShareRepository shares, PlayerRepository players,
                         JsonMapper json, Clock clock) {
        this.reports = reports;
        this.shares = shares;
        this.players = players;
        this.json = json;
        this.clock = clock;
    }

    /** What a public link shows: the report without its hidden parts and without who it belongs to. */
    public record PublicReport(String kind, Instant happenedAt, String data, Set<String> hidden) {
    }

    public void create(long worldId, long playerId, String kind, Instant at, Object data) {
        reports.save(new Report(worldId, playerId, kind, at, json.writeValueAsString(data)));
    }

    @Transactional(readOnly = true)
    public List<Report> list(long accountId, long worldId) {
        Player player = players.findByAccountIdAndWorldId(accountId, worldId)
                .orElseThrow(() -> GameException.notFound("not_joined"));
        return reports.findByPlayerIdOrderByHappenedAtDescIdDesc(player.getId(), PageRequest.of(0, PAGE_SIZE));
    }

    /** Opens a report of the account's player and marks it read. Other players' reports are "not found". */
    @Transactional
    public Report open(long accountId, long reportId) {
        Report report = reports.findById(reportId).orElseThrow(() -> GameException.notFound("report_not_found"));
        Player owner = players.findById(report.getPlayerId()).orElseThrow();
        if (owner.getAccountId() != accountId) {
            throw GameException.notFound("report_not_found");
        }
        report.markRead();
        return report;
    }

    /**
     * A public link to one of the account's reports. Hiding is fixed per link, and the same report with the same
     * hidden parts always gets the same link back.
     */
    @Transactional
    public String share(long accountId, long reportId, List<String> hide) {
        Report report = own(accountId, reportId);
        Set<String> parts = ReportHiding.fromColumn(report.getHidden());
        parts.addAll(ReportHiding.parse(hide));
        String hidden = ReportHiding.toColumn(parts);
        List<ReportShare> existing = shares.findByReportIdAndHidden(report.getId(), hidden);
        if (!existing.isEmpty()) {
            return existing.getFirst().getToken();
        }
        byte[] bytes = new byte[20];
        RANDOM.nextBytes(bytes);
        String token = HexFormat.of().formatHex(bytes);
        shares.save(new ReportShare(token, report.getId(), hidden, clock.instant()));
        return token;
    }

    /** Marks one of the account's reports important (kept for good) or not (expires like the others). */
    @Transactional
    public Report markImportant(long accountId, long reportId, boolean important) {
        Report report = own(accountId, reportId);
        report.setImportant(important);
        return report;
    }

    @Transactional(readOnly = true)
    public PublicReport publicReport(String token) {
        ReportShare share = shares.findById(token).orElseThrow(() -> GameException.notFound("report_not_found"));
        Report report = reports.findById(share.getReportId())
                .orElseThrow(() -> GameException.notFound("report_not_found"));
        Set<String> parts = ReportHiding.fromColumn(share.getHidden());
        return new PublicReport(report.getKind(), report.getHappenedAt(),
                ReportHiding.apply(json, report.getData(), parts), parts);
    }

    /** Sends a copy of one of the account's reports to another player of the same world. */
    @Transactional
    public void forward(long accountId, long reportId, String playerName, List<String> hide) {
        Report report = own(accountId, reportId);
        Player sender = players.findById(report.getPlayerId()).orElseThrow();
        Player receiver = players.findByName(report.getWorldId(), playerName == null ? "" : playerName.trim())
                .orElseThrow(() -> GameException.notFound("player_not_found"));
        if (receiver.getId().equals(sender.getId())) {
            throw GameException.conflict("cannot_forward_to_self");
        }
        Set<String> parts = ReportHiding.fromColumn(report.getHidden());
        parts.addAll(ReportHiding.parse(hide));
        reports.save(report.forwardTo(receiver.getId(), sender.getName(), ReportHiding.toColumn(parts),
                ReportHiding.apply(json, report.getData(), parts)));
    }

    private Report own(long accountId, long reportId) {
        Report report = reports.findById(reportId).orElseThrow(() -> GameException.notFound("report_not_found"));
        Player owner = players.findById(report.getPlayerId()).orElseThrow();
        if (owner.getAccountId() != accountId) {
            throw GameException.notFound("report_not_found");
        }
        return report;
    }
}
