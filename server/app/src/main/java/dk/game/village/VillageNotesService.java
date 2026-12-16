package dk.game.village;

import dk.game.common.GameException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Notes a player keeps on their own village (plain text, shown on the overview). */
@Service
public class VillageNotesService {

    public static final int MAX_BODY = 5_000;

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public VillageNotesService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public record Notes(String body) {
    }

    public Notes get(long accountId, long villageId) {
        long playerId = owner(accountId, villageId);
        List<String> rows = jdbc.queryForList(
                "select body from village_notes where village_id = ? and player_id = ?", String.class, villageId, playerId);
        return new Notes(rows.isEmpty() ? "" : rows.getFirst());
    }

    /** Saves the notes; empty text removes them. */
    @Transactional
    public Notes save(long accountId, long villageId, String body) {
        String text = body == null ? "" : body.strip();
        if (text.length() > MAX_BODY) {
            throw GameException.badRequest("notes_too_long");
        }
        long playerId = owner(accountId, villageId);
        if (text.isEmpty()) {
            jdbc.update("delete from village_notes where village_id = ? and player_id = ?", villageId, playerId);
        } else {
            jdbc.update("""
                    insert into village_notes (village_id, player_id, body, updated_at) values (?, ?, ?, ?)
                    on conflict (village_id, player_id) do update set body = excluded.body, updated_at = excluded.updated_at
                    """, villageId, playerId, text, Timestamp.from(clock.instant()));
        }
        return new Notes(text);
    }

    /** The player who owns the village, if it is the asking account's; otherwise "not found", never "forbidden". */
    private long owner(long accountId, long villageId) {
        List<Long> ids = jdbc.queryForList("""
                select p.id from villages v join players p on p.id = v.player_id
                where v.id = ? and p.account_id = ?
                """, Long.class, villageId, accountId);
        if (ids.isEmpty()) {
            throw GameException.notFound("village_not_found");
        }
        return ids.getFirst();
    }
}
