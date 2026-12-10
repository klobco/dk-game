package dk.game.admin;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** The record of everything admins changed. Written in the same transaction as the change itself. */
@Component
public class AdminLog {

    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final Clock clock;

    public AdminLog(JdbcTemplate jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    public record Entry(long id, long adminId, String adminEmail, String action, String targetType, Long targetId,
                        String details, Instant at) {
    }

    public void write(long adminId, String action, String targetType, Long targetId, Object details) {
        jdbc.update("insert into admin_actions (admin_id, action, target_type, target_id, details, created_at) "
                        + "values (?, ?, ?, ?, ?, ?)", adminId, action, targetType, targetId,
                json.writeValueAsString(details == null ? java.util.Map.of() : details), Timestamp.from(clock.instant()));
    }

    public List<Entry> recent(int limit, String targetType, Long targetId) {
        String where = targetType == null ? "" : " where l.target_type = ? and l.target_id = ?";
        Object[] args = targetType == null ? new Object[] {limit} : new Object[] {targetType, targetId, limit};
        return jdbc.query("select l.id, l.admin_id, a.email, l.action, l.target_type, l.target_id, l.details, "
                        + "l.created_at from admin_actions l join accounts a on a.id = l.admin_id" + where
                        + " order by l.created_at desc, l.id desc limit ?",
                (rs, i) -> new Entry(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5),
                        rs.getObject(6, Long.class), rs.getString(7), rs.getTimestamp(8).toInstant()), args);
    }
}
