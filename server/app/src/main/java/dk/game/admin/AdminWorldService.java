package dk.game.admin;

import dk.game.common.GameException;
import dk.game.config.BalanceConfigs;
import dk.game.world.World;
import dk.game.world.WorldRepository;
import dk.game.world.WorldSettings;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creating worlds and changing their settings. Every change is logged. */
@Service
public class AdminWorldService {

    public static final double MIN_MULTIPLIER = 0.05;
    public static final double MAX_MULTIPLIER = 100;

    private final WorldRepository worlds;
    private final BalanceConfigs balance;
    private final JdbcTemplate jdbc;
    private final AdminLog log;

    public AdminWorldService(WorldRepository worlds, BalanceConfigs balance, JdbcTemplate jdbc, AdminLog log) {
        this.worlds = worlds;
        this.balance = balance;
        this.jdbc = jdbc;
        this.log = log;
    }

    public record WorldStats(long players, long villages, long abandoned) {
    }

    public record AdminWorld(long id, WorldSettings settings, WorldStats stats) {
    }

    @Transactional(readOnly = true)
    public List<AdminWorld> list() {
        return worlds.findAll().stream().sorted((a, b) -> Long.compare(a.getId(), b.getId()))
                .map(w -> new AdminWorld(w.getId(), w.settings(), stats(w.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public AdminWorld get(long worldId) {
        World w = find(worldId);
        return new AdminWorld(w.getId(), w.settings(), stats(worldId));
    }

    public List<String> balanceVersions() {
        return balance.byVersion().keySet().stream().sorted().toList();
    }

    @Transactional
    public AdminWorld create(long adminId, WorldSettings settings) {
        WorldSettings s = validate(settings);
        if (worlds.existsByNameIgnoreCase(s.name())) {
            throw GameException.conflict("world_name_taken");
        }
        World world = worlds.save(new World(s));
        log.write(adminId, "world_created", "world", world.getId(), s);
        return get(world.getId());
    }

    @Transactional
    public AdminWorld update(long adminId, long worldId, WorldSettings settings) {
        World world = find(worldId);
        WorldSettings s = validate(settings);
        WorldSettings before = world.settings();
        if (!before.name().equalsIgnoreCase(s.name()) && worlds.existsByNameIgnoreCase(s.name())) {
            throw GameException.conflict("world_name_taken");
        }
        boolean populated = stats(worldId).villages() > 0;
        if (populated && s.mapSize() < before.mapSize()) {
            throw GameException.conflict("map_size_cannot_shrink");
        }
        if (populated && !s.configVersion().equals(before.configVersion())) {
            throw GameException.conflict("balance_version_locked");
        }
        world.apply(s);
        log.write(adminId, "world_updated", "world", worldId, Map.of("before", before, "after", s));
        return get(worldId);
    }

    private WorldSettings validate(WorldSettings s) {
        String name = s.name() == null ? "" : s.name().strip();
        if (name.length() < 3 || name.length() > 60) {
            throw GameException.badRequest("world_name_invalid");
        }
        for (double m : new double[] {s.speed(), s.unitSpeed(), s.recruitSpeed(), s.buildSpeed(), s.productionSpeed(),
                s.traderSpeed(), s.researchSpeed(), s.allegianceSpeed(), s.crownCost()}) {
            if (!(m >= MIN_MULTIPLIER && m <= MAX_MULTIPLIER)) {
                throw GameException.badRequest("world_setting_out_of_range");
            }
        }
        if (s.beginnerProtectionHours() < 0 || s.beginnerProtectionHours() > 24 * 30
                || s.mapSize() < 100 || s.mapSize() > 2000) {
            throw GameException.badRequest("world_setting_out_of_range");
        }
        if (s.configVersion() == null || !balance.byVersion().containsKey(s.configVersion())) {
            throw GameException.badRequest("unknown_balance_version");
        }
        if (s.startsAt() == null || (s.endsAt() != null && !s.endsAt().isAfter(s.startsAt()))) {
            throw GameException.badRequest("world_dates_invalid");
        }
        return new WorldSettings(name, s.speed(), s.unitSpeed(), s.recruitSpeed(), s.buildSpeed(), s.productionSpeed(),
                s.traderSpeed(), s.researchSpeed(), s.allegianceSpeed(), s.crownCost(), s.beginnerProtectionHours(),
                s.mapSize(), s.configVersion(), s.openForJoin(), s.startsAt(), s.endsAt());
    }

    private World find(long worldId) {
        return worlds.findById(worldId).orElseThrow(() -> GameException.notFound("world_not_found"));
    }

    private WorldStats stats(long worldId) {
        return jdbc.queryForObject("""
                select (select count(*) from players where world_id = ?),
                       (select count(*) from villages where world_id = ?),
                       (select count(*) from villages where world_id = ? and player_id is null)
                """, (rs, i) -> new WorldStats(rs.getLong(1), rs.getLong(2), rs.getLong(3)), worldId, worldId, worldId);
    }
}
