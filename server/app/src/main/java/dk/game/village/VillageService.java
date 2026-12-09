package dk.game.village;

import dk.game.common.GameException;
import dk.game.config.BalanceConfigs;
import dk.game.rules.BuildingDef;
import dk.game.rules.BuildingType;
import dk.game.rules.GameConfig;
import dk.game.rules.ResourceCalculator;
import dk.game.rules.Resources;
import dk.game.world.Player;
import dk.game.world.PlayerRepository;
import dk.game.world.World;
import dk.game.world.WorldRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VillageService {

    private final VillageRepository villages;
    private final PlayerRepository players;
    private final WorldRepository worlds;
    private final BalanceConfigs balance;
    private final Clock clock;

    public VillageService(VillageRepository villages, PlayerRepository players, WorldRepository worlds,
                          BalanceConfigs balance, Clock clock) {
        this.villages = villages;
        this.players = players;
        this.worlds = worlds;
        this.balance = balance;
        this.clock = clock;
    }

    /** The village as its owner sees it, with resources brought up to now. Other accounts get "not found". */
    @Transactional(readOnly = true)
    public VillageView viewOwn(long accountId, long villageId) {
        Village village = villages.findById(villageId).orElseThrow(() -> GameException.notFound("village_not_found"));
        Player owner = village.getPlayerId() == null ? null : players.findById(village.getPlayerId()).orElse(null);
        if (owner == null || owner.getAccountId() != accountId) {
            throw GameException.notFound("village_not_found");
        }
        World world = worlds.findById(village.getWorldId()).orElseThrow();
        return toView(village, world, balance.get(world.getConfigVersion()), clock.instant());
    }

    static VillageView toView(Village village, World world, GameConfig config, Instant now) {
        Map<BuildingType, Integer> levels = village.getBuildings();
        Resources perHour = config.productionPerHour(levels, world.getSpeed());
        double capacity = config.storageCapacity(levels);
        Resources current = ResourceCalculator.accumulate(
                village.getResources(), perHour, capacity, Duration.between(village.getResourcesAt(), now));

        int keepLevel = village.level(BuildingType.KEEP);
        List<VillageView.Building> buildings = new ArrayList<>();
        for (BuildingType type : BuildingType.values()) {
            BuildingDef def = config.building(type);
            int level = village.level(type);
            boolean maxed = level >= def.maxLevel();
            List<VillageView.Requirement> missing = def.requires().entrySet().stream()
                    .filter(req -> village.level(req.getKey()) < req.getValue())
                    .map(req -> new VillageView.Requirement(req.getKey().key(), req.getValue()))
                    .toList();
            buildings.add(new VillageView.Building(
                    type.key(),
                    level,
                    def.maxLevel(),
                    maxed ? null : config.upgradeCost(type, level + 1),
                    maxed ? null : config.buildSeconds(type, level + 1, keepLevel, world.getSpeed()),
                    missing));
        }

        return new VillageView(
                village.getId(),
                village.getWorldId(),
                village.getName(),
                village.getX(),
                village.getY(),
                current.floor(),
                perHour,
                capacity,
                new VillageView.Population(config.populationUsed(levels), config.populationCap(levels)),
                buildings,
                now);
    }
}
