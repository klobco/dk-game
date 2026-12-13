package dk.game.search;

import dk.game.common.GameException;
import dk.game.world.Player;
import dk.game.world.PlayerRepository;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Suggestions for text fields: players, villages and tribes whose name contains what the player typed. Matches that
 * start with the text come first. Read only; never locks anything.
 */
@Service
public class SuggestService {

    public static final int MAX_RESULTS = 5;
    static final int MIN_LENGTH = 2;
    static final int MAX_LENGTH = 40;
    private static final Pattern COORD = Pattern.compile("^(\\d{1,4})\\s*[|,;: ]\\s*(\\d{1,4})$");

    public enum Kind { PLAYER, VILLAGE, TRIBE }

    /** One suggestion. Fields that don't apply to the kind are null. */
    public record Suggestion(String kind, long id, String name, String tag, Integer x, Integer y, Long playerId,
                             String playerName, String bonus) {
    }

    private final JdbcTemplate jdbc;
    private final PlayerRepository players;

    public SuggestService(JdbcTemplate jdbc, PlayerRepository players) {
        this.jdbc = jdbc;
        this.players = players;
    }

    @Transactional(readOnly = true)
    public List<Suggestion> suggest(long accountId, long worldId, String kind, String query, Integer nearX,
                                    Integer nearY) {
        Player me = players.findByAccountIdAndWorldId(accountId, worldId)
                .orElseThrow(() -> GameException.notFound("not_joined"));
        Kind k = parseKind(kind);
        String q = query == null ? "" : query.strip();
        if (q.length() > MAX_LENGTH) {
            return List.of();
        }
        if (k == Kind.VILLAGE) {
            Matcher m = COORD.matcher(q);
            if (m.matches()) {
                return villageAt(worldId, Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
            }
        }
        if (q.length() < MIN_LENGTH) {
            return List.of();
        }
        String lower = q.toLowerCase(Locale.ROOT);
        String contains = "%" + escape(lower) + "%";
        String prefix = escape(lower) + "%";
        return switch (k) {
            case PLAYER -> players(worldId, me.getId(), lower, contains, prefix);
            case VILLAGE -> villages(worldId, lower, contains, prefix, nearX, nearY);
            case TRIBE -> tribes(worldId, lower, contains, prefix);
        };
    }

    private static Kind parseKind(String kind) {
        try {
            return Kind.valueOf(kind == null ? "" : kind.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw GameException.badRequest("invalid_suggest_kind");
        }
    }

    private List<Suggestion> players(long worldId, long selfId, String lower, String contains, String prefix) {
        return jdbc.query("""
                select p.id, p.name, t.tag from players p
                left join tribe_members tm on tm.player_id = p.id
                left join tribes t on t.id = tm.tribe_id
                where p.world_id = ? and p.id <> ? and lower(p.name) like ? escape '\\'
                order by case when lower(p.name) = ? then 0 when lower(p.name) like ? escape '\\' then 1 else 2 end,
                         length(p.name), lower(p.name)
                limit ?
                """, (rs, i) -> new Suggestion("player", rs.getLong(1), rs.getString(2), rs.getString(3),
                null, null, rs.getLong(1), rs.getString(2), null),
                worldId, selfId, contains, lower, prefix, MAX_RESULTS);
    }

    private List<Suggestion> villages(long worldId, String lower, String contains, String prefix, Integer nearX,
                                      Integer nearY) {
        int cx = nearX == null ? 0 : nearX;
        int cy = nearY == null ? 0 : nearY;
        // A player's name finds their villages, nearest first.
        return jdbc.query("""
                select v.id, v.name, v.x, v.y, v.player_id, p.name, v.bonus from villages v
                left join players p on p.id = v.player_id
                where v.world_id = ? and (lower(v.name) like ? escape '\\' or lower(p.name) like ? escape '\\')
                order by case when lower(p.name) = ? or lower(v.name) = ? then 0
                              when lower(v.name) like ? escape '\\' or lower(p.name) like ? escape '\\' then 1
                              else 2 end,
                         (v.x - ?) * (v.x - ?) + (v.y - ?) * (v.y - ?), v.id
                limit ?
                """, (rs, i) -> village(rs),
                worldId, contains, contains, lower, lower, prefix, prefix, cx, cx, cy, cy, MAX_RESULTS);
    }

    private List<Suggestion> villageAt(long worldId, int x, int y) {
        return jdbc.query("""
                select v.id, v.name, v.x, v.y, v.player_id, p.name, v.bonus from villages v
                left join players p on p.id = v.player_id
                where v.world_id = ? and v.x = ? and v.y = ?
                """, (rs, i) -> village(rs), worldId, x, y);
    }

    private static Suggestion village(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Suggestion("village", rs.getLong(1), rs.getString(2), null, rs.getInt(3), rs.getInt(4),
                rs.getObject(5, Long.class), rs.getString(6), rs.getString(7));
    }

    private List<Suggestion> tribes(long worldId, String lower, String contains, String prefix) {
        return jdbc.query("""
                select id, name, tag from tribes
                where world_id = ? and (lower(tag) like ? escape '\\' or lower(name) like ? escape '\\')
                order by case when lower(tag) = ? then 0
                              when lower(tag) like ? escape '\\' or lower(name) like ? escape '\\' then 1
                              else 2 end,
                         length(name), lower(name)
                limit ?
                """, (rs, i) -> new Suggestion("tribe", rs.getLong(1), rs.getString(2), rs.getString(3),
                null, null, null, null, null),
                worldId, contains, contains, lower, prefix, prefix, MAX_RESULTS);
    }

    /** Makes the typed text literal inside a LIKE pattern. */
    static String escape(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
