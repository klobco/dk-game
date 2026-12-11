package dk.game.world;

import dk.game.common.GameException;
import dk.game.config.BalanceConfigs;
import dk.game.rules.AbandonedSettings;
import dk.game.rules.GameConfig;
import dk.game.village.Village;
import dk.game.village.VillageRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorldService {

    private final WorldRepository worlds;
    private final PlayerRepository players;
    private final VillageRepository villages;
    private final SpawnLocator spawnLocator;
    private final BalanceConfigs balance;
    private final Clock clock;
    private final NpcVillageGenerator npcVillages;

    public WorldService(WorldRepository worlds, PlayerRepository players, VillageRepository villages,
                        SpawnLocator spawnLocator, BalanceConfigs balance, Clock clock,
                        NpcVillageGenerator npcVillages) {
        this.worlds = worlds;
        this.players = players;
        this.villages = villages;
        this.spawnLocator = spawnLocator;
        this.balance = balance;
        this.clock = clock;
        this.npcVillages = npcVillages;
    }

    @Transactional(readOnly = true)
    public List<World> listWorlds() {
        return worlds.findAll().stream()
                .filter(w -> w.getPurgedAt() == null)
                .sorted((a, b) -> Long.compare(a.getId(), b.getId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public World getWorld(long worldId) {
        return worlds.findById(worldId).orElseThrow(() -> GameException.notFound("world_not_found"));
    }

    @Transactional(readOnly = true)
    public List<Player> playersOf(long accountId) {
        return players.findByAccountId(accountId);
    }

    @Transactional(readOnly = true)
    public Player playerIn(long accountId, long worldId) {
        return players.findByAccountIdAndWorldId(accountId, worldId)
                .orElseThrow(() -> GameException.notFound("not_joined"));
    }

    @Transactional(readOnly = true)
    public List<Village> villagesOf(Player player) {
        return villages.findByPlayerIdOrderByIdAsc(player.getId());
    }

    /** Creates the account's player in a world and founds its first village. */
    @Transactional
    public Joined join(long accountId, long worldId, String playerName) {
        World world = getWorld(worldId);
        if (!world.isOpenForJoin() || world.hasEnded(clock.instant())) {
            throw GameException.conflict("world_closed");
        }
        if (players.findByAccountIdAndWorldId(accountId, worldId).isPresent()) {
            throw GameException.conflict("already_joined");
        }
        String name = playerName.trim();
        if (players.nameTaken(worldId, name)) {
            throw GameException.conflict("player_name_taken");
        }
        Instant now = clock.instant();
        Player player = players.save(new Player(accountId, worldId, name, now, now.plus(world.beginnerProtection())));

        GameConfig config = balance.get(world.getConfigVersion());
        SpawnLocator.Tile tile = spawnLocator.find(world);
        Village village = new Village(worldId, player.getId(), name, tile.x(), tile.y(),
                config.startResources(), config.startBuildings(), now);
        village.setPoints(config.villagePoints(village.getBuildings()));
        villages.save(village);
        placeAbandoned(world, config, tile, now);
        return new Joined(player, village);
    }

    /** A player who lost every village founds a new one, like a newcomer (without new protection). */
    @Transactional
    public Village restart(long playerId) {
        Player player = players.findByIdForUpdate(playerId).orElseThrow();
        List<Village> own = villages.findByPlayerIdOrderByIdAsc(playerId);
        if (!own.isEmpty()) {
            return own.getFirst();
        }
        World world = getWorld(player.getWorldId());
        GameConfig config = balance.get(world.getConfigVersion());
        Instant now = clock.instant();
        SpawnLocator.Tile tile = spawnLocator.find(world);
        Village village = new Village(world.getId(), playerId, player.getName(), tile.x(), tile.y(),
                config.startResources(), config.startBuildings(), now);
        village.setPoints(config.villagePoints(village.getBuildings()));
        villages.save(village);
        placeAbandoned(world, config, tile, now);
        return village;
    }

    /** Abandoned villages near a new player, so there is something to raid from the first day. */
    private void placeAbandoned(World world, GameConfig config, SpawnLocator.Tile around, Instant now) {
        AbandonedSettings settings = config.abandoned();
        for (int i = 0; i < settings.perNewPlayer(); i++) {
            spawnLocator.near(world, around, settings.minDistance(), settings.maxDistance()).ifPresent(tile -> {
                Village abandoned = new Village(world.getId(), null, "", tile.x(), tile.y(),
                        settings.resources(), settings.buildings(), now);
                abandoned.setPoints(config.villagePoints(abandoned.getBuildings()));
                villages.save(abandoned);
                npcVillages.startGrowth(world, abandoned, now);
            });
        }
    }

    public record Joined(Player player, Village village) {
    }
}
