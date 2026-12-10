package dk.game.manor;

import dk.game.rules.ConquestSettings;
import dk.game.village.VillageRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Counts a player's crown claims: every envoy they have (at home, in training, on the way or supporting) plus
 * every village beyond the first. The Nth claim locks N crowns, so the crowns free to spend are
 * {@code minted - (1 + 2 + ... + claims)}. Nothing is written when an envoy dies: it simply stops counting.
 */
@Component
public class Crowns {

    private static final String ENVOYS = """
            with own as (select id from villages where player_id = ?)
            select
              coalesce((select sum(count) from village_units where unit = 'ENVOY' and village_id in (select id from own)), 0)
            + coalesce((select sum(mu.count) from movement_units mu join movements m on m.id = mu.movement_id
                        where mu.unit = 'ENVOY' and m.home_village_id in (select id from own)), 0)
            + coalesce((select sum(su.count) from station_units su join stations s on s.id = su.station_id
                        where su.unit = 'ENVOY' and s.home_village_id in (select id from own)), 0)
            + coalesce((select sum(count - done) from recruit_orders where unit = 'ENVOY' and village_id in (select id from own)), 0)
            + greatest((select count(*) from own) - 1, 0)
            """;

    private final JdbcTemplate jdbc;
    private final VillageRepository villages;

    public Crowns(JdbcTemplate jdbc, VillageRepository villages) {
        this.jdbc = jdbc;
        this.villages = villages;
    }

    /** Claims of a player as stored right now (pending changes of this transaction are flushed first). */
    public long claims(long playerId) {
        villages.flush();
        Long claims = jdbc.queryForObject(ENVOYS, Long.class, playerId);
        return claims == null ? 0 : claims;
    }

    /** Crowns still free for new envoys. */
    public static long free(long minted, long claims) {
        return minted - ConquestSettings.crownsLocked(claims);
    }

    /** Crowns {@code count} more envoys need on top of {@code claims}: (claims+1) + ... + (claims+count). */
    public static long neededFor(long claims, long count) {
        return ConquestSettings.crownsLocked(claims + count) - ConquestSettings.crownsLocked(claims);
    }
}
