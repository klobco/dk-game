package dk.game.world;

import dk.game.config.BalanceConfigs;
import dk.game.event.GameEvent;
import dk.game.event.GameEventRepository;
import dk.game.rules.GameConfig;
import dk.game.village.Village;
import dk.game.village.VillageRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Scatters barbarian and bonus villages over a world's map until it has as many as the world's densities ask for
 * (percent of all tiles). Running it again only adds what is missing. Each village starts growing at a random
 * moment within its first growth interval, so they don't all grow at once.
 */
@Component
public class NpcVillageGenerator {

    /** Upper limit for one run, so a mistyped density can't stall the server. */
    public static final int MAX_PER_RUN = 20_000;

    private final VillageRepository villages;
    private final GameEventRepository events;
    private final BalanceConfigs balance;
    private final JdbcTemplate jdbc;
    private final RandomGenerator random;
    private final Clock clock;

    public NpcVillageGenerator(VillageRepository villages, GameEventRepository events, BalanceConfigs balance,
                               JdbcTemplate jdbc, RandomGenerator random, Clock clock) {
        this.villages = villages;
        this.events = events;
        this.balance = balance;
        this.jdbc = jdbc;
        this.random = random;
        this.clock = clock;
    }

    public record Filled(int barbarian, int bonus) {
    }

    public Filled fill(World world) {
        GameConfig config = balance.get(world.getConfigVersion());
        long tiles = (long) world.getMapSize() * world.getMapSize();
        long wantBarbarian = Math.round(tiles * world.getBarbarianDensity() / 100);
        long wantBonus = Math.round(tiles * world.getBonusDensity() / 100);
        long haveBarbarian = count(world, "player_id is null and bonus is null");
        long haveBonus = count(world, "bonus is not null");
        int addBarbarian = (int) Math.min(MAX_PER_RUN, Math.max(0, wantBarbarian - haveBarbarian));
        int addBonus = (int) Math.min(MAX_PER_RUN - addBarbarian, Math.max(0, wantBonus - haveBonus));

        Set<Long> taken = new HashSet<>();
        jdbc.query("select x, y from villages where world_id = ?", rs -> {
            taken.add(key(rs.getInt(1), rs.getInt(2)));
        }, world.getId());
        List<String> bonusKeys = new ArrayList<>(config.npc().bonuses().keySet());
        Instant now = clock.instant();
        int size = world.getMapSize();
        int placedBarbarian = 0;
        int placedBonus = 0;
        int attempts = (addBarbarian + addBonus) * 20;
        while ((placedBarbarian < addBarbarian || placedBonus < addBonus) && attempts-- > 0) {
            int x = random.nextInt(size);
            int y = random.nextInt(size);
            if (!taken.add(key(x, y))) {
                continue;
            }
            Village v = new Village(world.getId(), null, "", x, y, config.npc().resources(), config.npc().buildings(), now);
            v.setPoints(config.villagePoints(v.getBuildings()));
            if (placedBonus < addBonus) {
                v.setBonus(bonusKeys.get(random.nextInt(bonusKeys.size())));
                placedBonus++;
            } else {
                placedBarbarian++;
            }
            villages.save(v);
            startGrowth(world, v, now);
        }
        // Villages without an owner from before (abandoned ones near players) start growing too.
        for (Long id : jdbc.queryForList("select id from villages where world_id = ? and player_id is null "
                + "and grows_at is null and points < ?", Long.class, world.getId(), world.getNpcMaxPoints())) {
            villages.findById(id).ifPresent(v -> startGrowth(world, v, now));
        }
        return new Filled(placedBarbarian, placedBonus);
    }

    /** Sets the first growth of a village without an owner at a random moment within one interval. */
    public void startGrowth(World world, Village v, Instant now) {
        if (v.getPlayerId() != null || v.getGrowsAt() != null || world.getNpcMaxPoints() <= v.getPoints()) {
            return;
        }
        Duration interval = world.npcGrowthInterval(balance.get(world.getConfigVersion()).npc(), now);
        Instant growsAt = now.plusMillis((long) (interval.toMillis() * random.nextDouble(0.2, 1.2)));
        v.setGrowsAt(growsAt);
        events.save(new GameEvent(world.getId(), GameEvent.Type.NPC_GROWTH, v.getId(), growsAt, now));
    }

    private long count(World world, String where) {
        Long n = jdbc.queryForObject("select count(*) from villages where world_id = ? and " + where, Long.class,
                world.getId());
        return n == null ? 0 : n;
    }

    private static long key(int x, int y) {
        return ((long) x << 32) | (y & 0xffffffffL);
    }
}
