package dk.game.village;

import dk.game.common.GameException;
import dk.game.config.BalanceConfigs;
import dk.game.rules.BuildingDef;
import dk.game.rules.BuildingType;
import dk.game.rules.GameConfig;
import dk.game.rules.ResourceCalculator;
import dk.game.rules.Resources;
import dk.game.rules.UnitDef;
import dk.game.rules.UnitType;
import dk.game.world.Player;
import dk.game.world.PlayerRepository;
import dk.game.world.World;
import dk.game.world.WorldRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Brings villages up to date and shows them. Every change to a village goes through {@link #lockAndSettle}:
 * it locks the row, applies everything that finished since the last update (in time order, with production
 * counted at the old levels until each upgrade finished), then counts production up to now.
 */
@Service
public class VillageService {

    private final VillageRepository villages;
    private final BuildOrderRepository buildOrders;
    private final RecruitOrderRepository recruitOrders;
    private final PlayerRepository players;
    private final WorldRepository worlds;
    private final BalanceConfigs balance;
    private final Clock clock;

    public VillageService(VillageRepository villages, BuildOrderRepository buildOrders,
                          RecruitOrderRepository recruitOrders, PlayerRepository players, WorldRepository worlds, BalanceConfigs balance, Clock clock) {
        this.villages = villages;
        this.buildOrders = buildOrders;
        this.recruitOrders = recruitOrders;
        this.players = players;
        this.worlds = worlds;
        this.balance = balance;
        this.clock = clock;
    }

    /** A village locked for this transaction and settled to {@code now}, with its world and balance config. */
    public record Settled(Village village, World world, GameConfig config, List<BuildOrder> queue,
                          List<RecruitOrder> recruitQueue, Instant now) {
    }

    /** Locks and settles a village the account owns. Other accounts get "not found", never "forbidden". */
    @Transactional
    public Settled lockOwn(long accountId, long villageId) {
        Settled settled = lockAndSettle(villageId, clock.instant());
        Village village = settled.village();
        Player owner = village.getPlayerId() == null ? null : players.findById(village.getPlayerId()).orElse(null);
        if (owner == null || owner.getAccountId() != accountId) {
            throw GameException.notFound("village_not_found");
        }
        return settled;
    }

    @Transactional
    public Settled lockAndSettle(long villageId, Instant now) {
        Village village = villages.findByIdForUpdate(villageId)
                .orElseThrow(() -> GameException.notFound("village_not_found"));
        World world = worlds.findById(village.getWorldId()).orElseThrow();
        GameConfig config = balance.get(world.getConfigVersion());

        List<BuildOrder> queue = new ArrayList<>(buildOrders.findByVillageIdOrderByFinishesAtAscIdAsc(villageId));
        while (!queue.isEmpty() && !queue.getFirst().getFinishesAt().isAfter(now)) {
            BuildOrder done = queue.removeFirst();
            produceUntil(village, world, config, done.getFinishesAt());
            village.setLevel(done.getBuilding(), done.getTargetLevel());
            buildOrders.delete(done);
        }
        produceUntil(village, world, config, now);

        // Units finish one by one; each finished unit moves home at once. Training times were fixed when
        // ordering, so the order of builds and units does not matter here.
        List<RecruitOrder> recruitQueue = new ArrayList<>();
        for (RecruitOrder order : recruitOrders.findByVillageIdOrderByFinishesAtAscIdAsc(villageId)) {
            village.addUnits(order.getUnit(), order.collect(now));
            if (order.isComplete()) {
                recruitOrders.delete(order);
            } else {
                recruitQueue.add(order);
            }
        }
        return new Settled(village, world, config, queue, recruitQueue, now);
    }

    private static void produceUntil(Village village, World world, GameConfig config, Instant until) {
        if (!until.isAfter(village.getResourcesAt())) {
            return;
        }
        Map<BuildingType, Integer> levels = village.getBuildings();
        Resources produced = ResourceCalculator.accumulate(
                village.getResources(),
                config.productionPerHour(levels, world.getSpeed()),
                config.storageCapacity(levels),
                Duration.between(village.getResourcesAt(), until));
        village.setResources(produced, until);
    }

    @Transactional
    public VillageView viewOwn(long accountId, long villageId) {
        return toView(lockOwn(accountId, villageId));
    }

    /** Building levels after every queued order finishes. */
    static Map<BuildingType, Integer> queuedLevels(Village village, List<BuildOrder> queue) {
        Map<BuildingType, Integer> levels = new EnumMap<>(BuildingType.class);
        levels.putAll(village.getBuildings());
        for (BuildOrder order : queue) {
            levels.merge(order.getBuilding(), order.getTargetLevel(), Math::max);
        }
        return levels;
    }

    /** Population used by units at home and units still in training. */
    static long unitPopulation(Village village, List<RecruitOrder> recruitQueue, GameConfig config) {
        Map<UnitType, Long> counts = village.getUnits();
        for (RecruitOrder order : recruitQueue) {
            counts.merge(order.getUnit(), (long) order.remaining(), Long::sum);
        }
        return config.populationOfUnits(counts);
    }

    /** Population used by buildings (after the build queue) and units (including those in training). */
    static long populationUsed(Settled s) {
        return s.config().populationUsed(queuedLevels(s.village(), s.queue()))
                + unitPopulation(s.village(), s.recruitQueue(), s.config());
    }

    /** Why the next upgrade of {@code type} can't be ordered, ignoring resources; null when it can. */
    static String blockedBy(BuildingType type, Settled s) {
        Village village = s.village();
        List<BuildOrder> queue = s.queue();
        GameConfig config = s.config();
        Map<BuildingType, Integer> queued = queuedLevels(village, queue);
        BuildingDef def = config.building(type);
        int target = queued.getOrDefault(type, 0) + 1;
        if (target > def.maxLevel()) {
            return "max_level";
        }
        boolean requirementsMet = def.requires().entrySet().stream()
                .allMatch(req -> queued.getOrDefault(req.getKey(), 0) >= req.getValue());
        if (!requirementsMet) {
            return "requirements_not_met";
        }
        if (queue.size() >= config.buildQueueSize()) {
            return "queue_full";
        }
        long populationAfter = populationUsed(s) + config.populationForLevel(type, target);
        if (populationAfter > config.populationCap(village.getBuildings())) {
            return "not_enough_population";
        }
        return null;
    }

    static VillageView toView(Settled s) {
        Village village = s.village();
        GameConfig config = s.config();
        World world = s.world();
        Map<BuildingType, Integer> levels = village.getBuildings();
        Map<BuildingType, Integer> queued = queuedLevels(village, s.queue());
        int keepAfterQueue = queued.getOrDefault(BuildingType.KEEP, 0);

        List<VillageView.Building> buildings = new ArrayList<>();
        for (BuildingType type : BuildingType.values()) {
            BuildingDef def = config.building(type);
            int queuedLevel = queued.getOrDefault(type, 0);
            boolean maxed = queuedLevel >= def.maxLevel();
            List<VillageView.Requirement> missing = def.requires().entrySet().stream()
                    .filter(req -> queued.getOrDefault(req.getKey(), 0) < req.getValue())
                    .map(req -> new VillageView.Requirement(req.getKey().key(), req.getValue()))
                    .toList();
            buildings.add(new VillageView.Building(
                    type.key(),
                    village.level(type),
                    queuedLevel,
                    def.maxLevel(),
                    maxed ? null : config.upgradeCost(type, queuedLevel + 1),
                    maxed ? null : config.buildSeconds(type, queuedLevel + 1, keepAfterQueue, world.getSpeed()),
                    missing,
                    blockedBy(type, s)));
        }

        List<VillageView.QueuedBuild> queue = s.queue().stream()
                .map(o -> new VillageView.QueuedBuild(o.getId(), o.getBuilding().key(), o.getTargetLevel(),
                        o.getStartsAt(), o.getFinishesAt()))
                .toList();

        List<VillageView.Unit> units = new ArrayList<>();
        for (UnitType type : UnitType.values()) {
            UnitDef def = config.unit(type);
            int buildingLevel = village.level(def.building());
            long training = s.recruitQueue().stream()
                    .filter(o -> o.getUnit() == type).mapToLong(RecruitOrder::remaining).sum();
            units.add(new VillageView.Unit(
                    type.key(),
                    def.building().key(),
                    def.requiredLevel(),
                    village.units(type),
                    training,
                    def.cost(),
                    def.population(),
                    buildingLevel > 0 ? config.recruitMillisPerUnit(type, buildingLevel, world.getSpeed()) : null,
                    def.unitClass().name().toLowerCase(Locale.ROOT),
                    def.attack(),
                    def.defenseInfantry(),
                    def.defenseCavalry(),
                    def.minutesPerTile() / world.getSpeed(),
                    def.carry(),
                    buildingLevel < def.requiredLevel() ? "building_too_low" : null));
        }

        List<VillageView.QueuedRecruit> recruitQueue = s.recruitQueue().stream()
                .map(o -> new VillageView.QueuedRecruit(o.getId(), o.getBuilding().key(), o.getUnit().key(),
                        o.getCount(), o.getDone(), o.getPerUnitMillis(), o.getStartsAt(), o.getFinishesAt()))
                .toList();

        return new VillageView(
                village.getId(),
                village.getWorldId(),
                village.getName(),
                village.getX(),
                village.getY(),
                village.getResources().floor(),
                config.productionPerHour(levels, world.getSpeed()),
                config.storageCapacity(levels),
                new VillageView.Population(populationUsed(s), config.populationCap(levels)),
                buildings,
                queue,
                config.buildQueueSize(),
                units,
                recruitQueue,
                s.now());
    }
}
