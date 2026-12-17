package dk.game.village;

import dk.game.army.ArmyLoader;
import dk.game.army.ArmyState;
import dk.game.army.ArrivalHandler;
import dk.game.army.Movement;
import dk.game.army.MovementRepository;
import dk.game.common.GameException;
import dk.game.config.BalanceConfigs;
import dk.game.rules.BuildingDef;
import dk.game.rules.BuildingType;
import dk.game.event.GameEvent;
import dk.game.event.GameEventRepository;
import dk.game.rules.GameConfig;
import dk.game.rules.NpcRules;
import java.util.Optional;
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
import java.util.Comparator;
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
    private final ResearchOrderRepository researchOrders;
    private final MovementRepository movements;
    private final ArrivalHandler arrivals;
    private final ArmyLoader army;
    private final PlayerRepository players;
    private final WorldRepository worlds;
    private final BalanceConfigs balance;
    private final Clock clock;
    private final GameEventRepository events;

    public VillageService(VillageRepository villages, BuildOrderRepository buildOrders,
                          RecruitOrderRepository recruitOrders, ResearchOrderRepository researchOrders,
                          MovementRepository movements,
                          ArrivalHandler arrivals, ArmyLoader army, PlayerRepository players, WorldRepository worlds, BalanceConfigs balance, Clock clock,
                          GameEventRepository events) {
        this.villages = villages;
        this.buildOrders = buildOrders;
        this.recruitOrders = recruitOrders;
        this.researchOrders = researchOrders;
        this.movements = movements;
        this.arrivals = arrivals;
        this.army = army;
        this.players = players;
        this.worlds = worlds;
        this.balance = balance;
        this.clock = clock;
        this.events = events;
    }

    /** A village locked for this transaction and settled to {@code now}, with its world and balance config. */
    public record Settled(Village village, World world, GameConfig config, List<BuildOrder> queue,
                          List<RecruitOrder> recruitQueue, List<ResearchOrder> researchQueue, ArmyState army,
                          Instant now) {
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
        GameConfig config = balance.forWorld(world);

        List<BuildOrder> queue = new ArrayList<>(buildOrders.findByVillageIdOrderByFinishesAtAscIdAsc(villageId));
        List<RecruitOrder> recruitQueue = new ArrayList<>(recruitOrders.findByVillageIdOrderByFinishesAtAscIdAsc(villageId));
        List<ResearchOrder> researchQueue = new ArrayList<>(researchOrders.findByVillageIdOrderByFinishesAtAscIdAsc(villageId));

        // Everything happens in time order: an army arriving at 12:00 meets the units and resources the
        // village had at 12:00, including buildings and units that finished just before.
        for (Movement arrival : movements.findByToVillageIdAndArrivesAtLessThanEqualOrderByArrivesAtAscIdAsc(villageId, now)) {
            advance(village, world, config, queue, recruitQueue, researchQueue, arrival.getArrivesAt());
            if (arrivals.arrive(village, world, config, arrival)) {
                // The village changed hands: training and research of the old owner are dropped.
                recruitOrders.deleteAll(recruitQueue);
                recruitQueue.clear();
                researchOrders.deleteAll(researchQueue);
                researchQueue.clear();
            }
        }
        advance(village, world, config, queue, recruitQueue, researchQueue, now);
        return new Settled(village, world, config, queue, recruitQueue, researchQueue, army.load(village), now);
    }

    /** Re-reads troops on the way and in other villages after they changed in this transaction. */
    public Settled reloadArmy(Settled s) {
        return new Settled(s.village(), s.world(), s.config(), s.queue(), s.recruitQueue(), s.researchQueue(),
                army.load(s.village()), s.now());
    }

    /** Applies finished builds and units and counts production up to {@code until}. */
    private void advance(Village village, World world, GameConfig config, List<BuildOrder> queue,
                         List<RecruitOrder> recruitQueue, List<ResearchOrder> researchQueue, Instant until) {
        while (!researchQueue.isEmpty() && !researchQueue.getFirst().getFinishesAt().isAfter(until)) {
            ResearchOrder done = researchQueue.removeFirst();
            village.setTech(done.getUnit(), done.getTargetLevel());
            researchOrders.delete(done);
        }
        while (!queue.isEmpty() && !queue.getFirst().getFinishesAt().isAfter(until)) {
            BuildOrder done = queue.removeFirst();
            produceUntil(village, world, config, done.getFinishesAt());
            village.setLevel(done.getBuilding(), done.getTargetLevel());
            village.setPoints(config.villagePoints(village.getBuildings()));
            buildOrders.delete(done);
        }
        growUntil(village, world, config, until);
        produceUntil(village, world, config, until);

        // Units finish one by one; each finished unit moves home at once. Training times were fixed when
        // ordering, so builds finishing in between do not change them.
        for (var it = recruitQueue.iterator(); it.hasNext(); ) {
            RecruitOrder order = it.next();
            village.addUnits(order.getUnit(), order.collect(until));
            if (order.isComplete()) {
                recruitOrders.delete(order);
                it.remove();
            }
        }
    }

    /**
     * A village without an owner grows one building level at each {@code growsAt} up to {@code until}, until it
     * reaches the world's NPC point limit. Each step books the event that wakes the village for the next one.
     */
    private void growUntil(Village village, World world, GameConfig config, Instant until) {
        while (village.getPlayerId() == null && village.getGrowsAt() != null && !village.getGrowsAt().isAfter(until)) {
            Instant at = village.getGrowsAt();
            produceUntil(village, world, config, at);
            Optional<BuildingType> grows = village.getPoints() >= world.getNpcMaxPoints() ? Optional.empty()
                    : NpcRules.nextGrowth(config, village.getBuildings(), village.bonusDef(config),
                            village.getId() * 7919L + at.getEpochSecond());
            if (grows.isEmpty()) {
                village.setGrowsAt(null);
                return;
            }
            village.setLevel(grows.get(), village.level(grows.get()) + 1);
            village.setPoints(config.villagePoints(village.getBuildings()));
            Instant next = at.plus(world.npcGrowthInterval(config.npc(), at));
            village.setGrowsAt(next);
            events.save(new GameEvent(world.getId(), GameEvent.Type.NPC_GROWTH, village.getId(), next, at));
        }
    }

    private static void produceUntil(Village village, World world, GameConfig config, Instant until) {
        if (!until.isAfter(village.getResourcesAt())) {
            return;
        }
        Map<BuildingType, Integer> levels = village.getBuildings();
        Resources produced = ResourceCalculator.accumulate(
                village.getResources(),
                config.productionPerHour(levels, world.productionPace(), village.bonusDef(config)),
                config.storageCapacity(levels, village.bonusDef(config)),
                Duration.between(village.getResourcesAt(), until));
        village.setResources(produced, until);
    }

    @Transactional
    public VillageView viewOwn(long accountId, long villageId) {
        return toView(lockOwn(accountId, villageId));
    }

    /** Renames an own village (from the Keep screen). Names need not be unique; coordinates identify villages. */
    @Transactional
    public VillageView rename(long accountId, long villageId, String name) {
        String clean = VillageNames.normalize(name);
        Settled s = lockOwn(accountId, villageId);
        s.village().rename(clean);
        return toView(s);
    }

    /** One building's screen: what it does now and at the next level it would get (after the queue). */
    @Transactional
    public BuildingDetail buildingDetail(long accountId, long villageId, BuildingType type) {
        Settled s = lockOwn(accountId, villageId);
        GameConfig config = s.config();
        double production = s.world().productionPace();
        double build = s.world().buildPace();
        Map<BuildingType, Integer> queued = queuedLevels(s.village(), s.queue());
        int level = s.village().level(type);
        int queuedLevel = queued.getOrDefault(type, 0);
        int keepAfterQueue = queued.getOrDefault(BuildingType.KEEP, 0);
        int max = config.building(type).maxLevel();
        int l = queuedLevel + 1;
        BuildingDetail.Row next = l > max ? null : new BuildingDetail.Row(l, config.effectAt(type, l, production),
                config.upgradeCost(type, l), config.buildSeconds(type, l, keepAfterQueue, build),
                config.populationForLevel(type, l));
        return new BuildingDetail(type.key(), level, queuedLevel, max, GameConfig.effectKey(type),
                config.effectAt(type, level, production), next);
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

    /** Population used by units at home, away (on the way or supporting) and still in training. */
    static long unitPopulation(Village village, List<RecruitOrder> recruitQueue, ArmyState army, GameConfig config) {
        Map<UnitType, Long> counts = village.getUnits();
        army.away().forEach((type, count) -> counts.merge(type, count, Long::sum));
        for (RecruitOrder order : recruitQueue) {
            counts.merge(order.getUnit(), (long) order.remaining(), Long::sum);
        }
        return config.populationOfUnits(counts);
    }

    /** Population used by buildings (after the build queue) and units (including those in training). */
    static long populationUsed(Settled s) {
        return s.config().populationUsed(queuedLevels(s.village(), s.queue()))
                + unitPopulation(s.village(), s.recruitQueue(), s.army(), s.config());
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
        if (populationAfter > config.populationCap(village.getBuildings(), village.bonusDef(config))) {
            return "not_enough_population";
        }
        return null;
    }

    public static VillageView toView(Settled s) {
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
                    maxed ? null : config.buildSeconds(type, queuedLevel + 1, keepAfterQueue, world.buildPace()),
                    maxed ? null : config.populationForLevel(type, queuedLevel + 1),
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
                    buildingLevel > 0 ? config.recruitMillisPerUnit(type, buildingLevel, world.recruitPace(), village.bonusDef(config)) : null,
                    def.unitClass().name().toLowerCase(Locale.ROOT),
                    def.attack(),
                    def.defenseInfantry(),
                    def.defenseCavalry(),
                    def.minutesPerTile() / world.unitPace(),
                    def.carry(),
                    config.techLevel(type, village.getTechs()),
                    buildingLevel < def.requiredLevel() ? "building_too_low"
                            : config.techLevel(type, village.getTechs()) == 0 ? "not_researched" : null));
        }

        List<VillageView.QueuedRecruit> recruitQueue = s.recruitQueue().stream()
                .map(o -> new VillageView.QueuedRecruit(o.getId(), o.getBuilding().key(), o.getUnit().key(),
                        o.getCount(), o.getDone(), o.getPerUnitMillis(), o.getStartsAt(), o.getFinishesAt()))
                .toList();

        ArmyState army = s.army();
        List<VillageView.MovementView> movementViews = new ArrayList<>();
        for (Movement m : army.own()) {
            boolean back = m.getKind() == Movement.Kind.RETURN || m.getKind() == Movement.Kind.TRADE_RETURN;
            boolean goods = m.getKind() == Movement.Kind.RETURN || m.getKind() == Movement.Kind.TRADE;
            movementViews.add(new VillageView.MovementView(m.getId(), m.getKind().name().toLowerCase(Locale.ROOT),
                    back ? "returning" : "outgoing", army.refs().get(m.getFromVillageId()),
                    army.refs().get(m.getToVillageId()), m.getDepartsAt(), m.getArrivesAt(),
                    m.getKind().isTrade() ? null : ArrivalHandler.byKey(m.getUnits()),
                    goods ? m.getLoot().floor() : null));
        }
        for (Movement m : army.incoming()) {
            movementViews.add(new VillageView.MovementView(m.getId(), m.getKind().name().toLowerCase(Locale.ROOT),
                    "incoming", army.refs().get(m.getFromVillageId()), army.refs().get(m.getToVillageId()),
                    m.getDepartsAt(), m.getArrivesAt(),
                    m.getKind() == Movement.Kind.SUPPORT ? ArrivalHandler.byKey(m.getUnits()) : null,
                    m.getKind() == Movement.Kind.TRADE ? m.getLoot().floor() : null));
        }
        movementViews.sort(Comparator.comparing(VillageView.MovementView::arrivesAt));
        List<VillageView.StationView> here = army.hosted().stream()
                .map(st -> new VillageView.StationView(st.getId(), army.refs().get(st.getHomeVillageId()),
                        ArrivalHandler.byKey(st.getUnits())))
                .toList();
        List<VillageView.StationView> away = army.awayStations().stream()
                .map(st -> new VillageView.StationView(st.getId(), army.refs().get(st.getHostVillageId()),
                        ArrivalHandler.byKey(st.getUnits())))
                .toList();

        return new VillageView(
                village.getId(),
                village.getWorldId(),
                village.getPlayerId(),
                village.getName(),
                village.getX(),
                village.getY(),
                village.getResources().floor(),
                config.productionPerHour(levels, world.productionPace(), village.bonusDef(config)),
                config.storageCapacity(levels, village.bonusDef(config)),
                new VillageView.Population(populationUsed(s), config.populationCap(levels, village.bonusDef(config)),
                        config.populationUsed(queued), unitPopulation(village, s.recruitQueue(), s.army(), config)),
                buildings,
                queue,
                config.buildQueueSize(),
                units,
                recruitQueue,
                movementViews,
                here,
                away,
                army.unreadReports(),
                army.unreadMessages(),
                army.tribeNotices(),
                army.protectedUntil() != null && army.protectedUntil().isAfter(s.now()) ? army.protectedUntil() : null,
                village.getPoints(),
                (int) Math.floor(village.allegiance(config, s.now(), world.allegiancePace())),
                village.getBonus(),
                s.now());
    }
}
