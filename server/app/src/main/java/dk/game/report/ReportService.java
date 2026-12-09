package dk.game.report;

import dk.game.common.GameException;
import dk.game.world.Player;
import dk.game.world.PlayerRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
public class ReportService {

    public static final int PAGE_SIZE = 50;

    private final ReportRepository reports;
    private final PlayerRepository players;
    private final JsonMapper json;

    public ReportService(ReportRepository reports, PlayerRepository players, JsonMapper json) {
        this.reports = reports;
        this.players = players;
        this.json = json;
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
}
