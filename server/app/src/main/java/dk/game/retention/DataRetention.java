package dk.game.retention;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Keeps the database small. Reports not marked important are deleted after {@code game.reports.retention-days}
 * (their share links go with them), and once a world has ended all of its game data is deleted. The world row
 * itself stays, with {@code purged_at} set, so the admin log still points somewhere.
 */
@Service
public class DataRetention {

    private static final Logger log = LoggerFactory.getLogger(DataRetention.class);
    private static final int BATCH = 5000;

    /** Deleted in this order, so nothing still points at a deleted row. */
    private static final List<String> WORLD_TABLES = List.of(
            "delete from village_notes where player_id in (select id from players where world_id = ?)",
            "delete from reports where world_id = ?",
            "delete from conversations where world_id = ?",
            "delete from market_offers where world_id = ?",
            "delete from events where world_id = ?",
            "delete from tribes where world_id = ?",
            "delete from movements where world_id = ?",
            "delete from villages where world_id = ?",
            "delete from players where world_id = ?");

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final Duration reportRetention;

    public DataRetention(JdbcTemplate jdbc, TransactionTemplate tx, Clock clock,
                         @Value("${game.reports.retention-days:60}") int retentionDays) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.clock = clock;
        this.reportRetention = Duration.ofDays(retentionDays);
    }

    public void runOnce() {
        int reports = deleteExpiredReports();
        int worlds = purgeEndedWorlds();
        if (reports > 0 || worlds > 0) {
            log.info("Retention: deleted {} old reports, purged {} ended worlds", reports, worlds);
        }
    }

    /** Deletes reports older than the retention time that nobody marked important, in small batches. */
    public int deleteExpiredReports() {
        Instant before = clock.instant().minus(reportRetention);
        int total = 0;
        while (true) {
            Integer n = tx.execute(s -> jdbc.update("delete from reports where id in (select id from reports "
                    + "where not important and happened_at < ? limit " + BATCH + ")",
                    java.sql.Timestamp.from(before)));
            int deleted = n == null ? 0 : n;
            total += deleted;
            if (deleted < BATCH) {
                return total;
            }
        }
    }

    /** Deletes everything that belonged to worlds whose end time has passed, one world per transaction. */
    public int purgeEndedWorlds() {
        Instant now = clock.instant();
        List<Long> ended = jdbc.queryForList("select id from worlds where ends_at is not null and ends_at <= ? "
                + "and purged_at is null order by id", Long.class, java.sql.Timestamp.from(now));
        for (Long worldId : ended) {
            tx.executeWithoutResult(s -> purge(worldId, now));
        }
        return ended.size();
    }

    private void purge(long worldId, Instant now) {
        // Lock the world row so two servers never purge the same world at once.
        Long locked = jdbc.query("select id from worlds where id = ? and purged_at is null for update skip locked",
                rs -> rs.next() ? rs.getLong(1) : null, worldId);
        if (locked == null) {
            return;
        }
        for (String sql : WORLD_TABLES) {
            jdbc.update(sql, worldId);
        }
        jdbc.update("update worlds set purged_at = ?, open_for_join = false where id = ?",
                java.sql.Timestamp.from(now), worldId);
        log.info("World {} ended: its game data was deleted", worldId);
    }
}
