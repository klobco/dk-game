package dk.game.army;

import dk.game.event.GameEvent;
import dk.game.event.GameEventRepository;
import dk.game.market.MarketOffer;
import dk.game.market.MarketOfferRepository;
import dk.game.report.ReportService;
import dk.game.rules.BattleRules;
import dk.game.rules.BuildingType;
import dk.game.rules.ConquestRules;
import dk.game.rules.GameConfig;
import dk.game.rules.LootRules;
import dk.game.rules.MapRules;
import dk.game.rules.NpcRules;
import dk.game.rules.Resources;
import dk.game.rules.SiegeRules;
import dk.game.rules.UnitType;
import dk.game.village.Village;
import dk.game.village.VillageNames;
import dk.game.village.VillageRepository;
import dk.game.world.PlayerRepository;
import dk.game.world.World;
import java.time.Instant;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;

/**
 * What happens when troops reach a village. Called only from {@code VillageService.lockAndSettle} with the
 * target village locked and settled to the arrival time, so it sees exactly what the village had then.
 */
@Component
public class ArrivalHandler {

    private final MovementRepository movements;
    private final StationRepository stations;
    private final VillageRepository villages;
    private final GameEventRepository events;
    private final ReportService reports;
    private final ArmyLoader loader;
    private final MarketOfferRepository offers;
    private final PlayerRepository players;

    public ArrivalHandler(MovementRepository movements, StationRepository stations, VillageRepository villages,
                          GameEventRepository events, ReportService reports, ArmyLoader loader,
                          MarketOfferRepository offers, PlayerRepository players) {
        this.offers = offers;
        this.players = players;
        this.movements = movements;
        this.stations = stations;
        this.villages = villages;
        this.events = events;
        this.reports = reports;
        this.loader = loader;
    }

    /** Units as {@code key -> count}, the shape used in the API and in reports. */
    public static Map<String, Long> byKey(Map<UnitType, Long> units) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (UnitType type : UnitType.values()) {
            Long count = units.get(type);
            if (count != null && count > 0) {
                out.put(type.key(), count);
            }
        }
        return out;
    }

    /** Resolves one arrival. Returns true when the village changed hands (its training queues must go). */
    public boolean arrive(Village village, World world, GameConfig config, Movement movement) {
        boolean conquered = false;
        switch (movement.getKind()) {
            case ATTACK -> conquered = battle(village, world, config, movement);
            case SUPPORT -> support(village, movement);
            case RETURN -> returnHome(village, config, movement);
            case TRADE -> deliver(village, world, config, movement);
            case TRADE_RETURN -> {
                // Merchants are home again; they are free as soon as the movement is gone.
            }
        }
        movements.delete(movement);
        return conquered;
    }

    private void support(Village host, Movement movement) {
        Station station = stations.findByHostVillageIdAndHomeVillageId(host.getId(), movement.getHomeVillageId())
                .orElseGet(() -> new Station(host.getId(), movement.getHomeVillageId(), movement.getArrivesAt()));
        station.add(movement.getUnits());
        stations.save(station);
        UnitsReport report = new UnitsReport(loader.ref(movement.getHomeVillageId()), loader.ref(host.getId()),
                byKey(movement.getUnits()));
        notifyBoth(host.getWorldId(), movement.getHomeVillageId(), host, "support_arrived", "support_received",
                movement.getArrivesAt(), report);
    }

    /** Support or other troops reaching a village: who sent what where. */
    public record UnitsReport(VillageRef from, VillageRef to, Map<String, Long> units) {
    }

    /** A merchant delivery; {@code lost} is what did not fit into the storehouse. */
    public record TradeReport(VillageRef from, VillageRef to, Resources goods, Resources lost) {
    }

    /**
     * Reports one event to the sending village's player ({@code senderKind}) and, when someone else owns the
     * receiving village, to them too ({@code receiverKind}).
     */
    private void notifyBoth(long worldId, long senderVillageId, Village receiver, String senderKind,
                            String receiverKind, Instant at, Object data) {
        Long sender = villages.findById(senderVillageId).map(Village::getPlayerId).orElse(null);
        if (sender != null) {
            reports.create(worldId, sender, senderKind, at, data);
        }
        if (receiver.getPlayerId() != null && !receiver.getPlayerId().equals(sender)) {
            reports.create(worldId, receiver.getPlayerId(), receiverKind, at, data);
        }
    }

    private void returnHome(Village home, GameConfig config, Movement movement) {
        movement.getUnits().forEach(home::addUnits);
        fill(home, config, movement.getLoot());
    }

    /** Merchants unload their goods and set off home empty. */
    private void deliver(Village target, World world, GameConfig config, Movement trade) {
        Resources before = target.getResources();
        fill(target, config, trade.getLoot());
        Resources kept = target.getResources().minus(before);
        Resources lost = trade.getLoot().minus(kept).floor();
        TradeReport report = new TradeReport(loader.ref(trade.getHomeVillageId()), loader.ref(target.getId()),
                trade.getLoot().floor(), new Resources(Math.max(0, lost.timber()), Math.max(0, lost.stone()),
                        Math.max(0, lost.ore())));
        notifyBoth(world.getId(), trade.getHomeVillageId(), target, "trade_delivered", "trade_received",
                trade.getArrivesAt(), report);
        Instant at = trade.getArrivesAt();
        Instant back = at.plus(java.time.Duration.between(trade.getDepartsAt(), at));
        Movement home = new Movement(world.getId(), Movement.Kind.TRADE_RETURN, trade.getHomeVillageId(),
                target.getId(), trade.getHomeVillageId(), Map.of(), Resources.ZERO, at, back);
        home.setMerchants(trade.getMerchants());
        movements.save(home);
        events.save(new GameEvent(world.getId(), GameEvent.Type.MOVEMENT_ARRIVED, trade.getHomeVillageId(), back, at));
    }

    /** Adds goods up to the storehouse capacity; the rest is lost (amounts already above stay as they are). */
    private static void fill(Village village, GameConfig config, Resources goods) {
        if (goods.timber() + goods.stone() + goods.ore() <= 0) {
            return;
        }
        double cap = config.storageCapacity(village.getBuildings(), village.bonusDef(config));
        Resources have = village.getResources();
        village.setResources(new Resources(
                Math.max(have.timber(), Math.min(cap, have.timber() + goods.timber())),
                Math.max(have.stone(), Math.min(cap, have.stone() + goods.stone())),
                Math.max(have.ore(), Math.min(cap, have.ore() + goods.ore()))), village.getResourcesAt());
    }

    /** Battle report content. Defender fields are null in the attacker's copy when no attacker survived. */
    public record BattleReport(VillageRef attacker, VillageRef defender, boolean attackerWon,
                               Map<String, Long> attackerSent, Map<String, Long> attackerLost,
                               Map<String, Long> defenderUnits, Map<String, Long> defenderLost,
                               Resources loot, long carryCapacity, int rampartLevel, Siege siege,
                               Conquest conquest) {
    }

    /** Envoys' work, null when no Envoy survived a won attack. Allegiance as whole numbers. */
    public record Conquest(int allegianceBefore, int allegianceAfter, boolean conquered) {
    }

    /**
     * Siege damage, null when no siege engines took part. {@code rampartInBattle} is the level the defenders
     * fought with; {@code rampartAfter} and {@code targetAfter} the levels left after the attack.
     */
    public record Siege(int rampartInBattle, int rampartAfter, String target, int targetBefore, int targetAfter) {
    }

    private boolean battle(Village target, World world, GameConfig config, Movement attack) {
        Instant at = attack.getArrivesAt();
        Map<UnitType, Long> attackers = attack.getUnits();
        Long previousOwner = null;

        Map<UnitType, Long> home = target.getUnits();
        List<Station> hosted = stations.findByHostVillageIdOrderByIdAsc(target.getId());
        Map<UnitType, Long> defenders = new EnumMap<>(UnitType.class);
        defenders.putAll(home);
        hosted.forEach(st -> st.getUnits().forEach((t, c) -> defenders.merge(t, c, Long::sum)));

        int rampart = target.level(BuildingType.RAMPART);
        long rams = attackers.getOrDefault(UnitType.RAM, 0L);
        long trebuchets = attackers.getOrDefault(UnitType.TREBUCHET, 0L);
        int rampartInBattle = SiegeRules.rampartInBattle(config, rampart, rams);
        // Smithy upgrades: the attackers fight with their home village's research (as last settled, read
        // without a lock), every defender with the defending village's.
        Map<UnitType, Integer> attackerTech = villages.findById(attack.getHomeVillageId())
                .map(Village::getTechs).orElse(Map.of());
        BattleRules.Result result = BattleRules.fight(config, attackers, defenders, rampartInBattle, attackerTech,
                target.getTechs());

        // Every defending group (the village's own and each support) loses the same share.
        Map<UnitType, Long> defenderLost = new EnumMap<>(UnitType.class);
        BattleRules.losses(home, result.defenderLossRatio()).forEach((type, lost) -> {
            target.addUnits(type, -lost);
            defenderLost.merge(type, lost, Long::sum);
        });
        for (Station station : hosted) {
            Map<UnitType, Long> lost = BattleRules.losses(station.getUnits(), result.defenderLossRatio());
            lost.forEach((type, count) -> defenderLost.merge(type, count, Long::sum));
            station.lose(lost);
            if (station.isEmpty()) {
                stations.delete(station);
            }
        }

        Map<UnitType, Long> survivors = new EnumMap<>(UnitType.class);
        attackers.forEach((type, count) -> {
            long left = count - result.attackerLosses().getOrDefault(type, 0L);
            if (left > 0) {
                survivors.put(type, left);
            }
        });

        // Siege damage after a won attack: surviving rams tear down the Rampart, surviving trebuchets the target.
        Siege siege = null;
        if (rams > 0 || trebuchets > 0) {
            int rampartAfter = rampart;
            BuildingType aim = attack.getSiegeTarget();
            int before = target.level(aim);
            int after = before;
            if (result.attackerWon()) {
                rampartAfter = SiegeRules.rampartAfter(config, rampart, survivors.getOrDefault(UnitType.RAM, 0L));
                target.setLevel(BuildingType.RAMPART, rampartAfter);
                before = target.level(aim);
                after = SiegeRules.buildingAfter(config, aim, before, survivors.getOrDefault(UnitType.TREBUCHET, 0L));
                target.setLevel(aim, after);
                target.setPoints(config.villagePoints(target.getBuildings()));
            }
            siege = new Siege(rampartInBattle, rampartAfter, trebuchets > 0 ? aim.key() : null, before, after);
        }

        // Surviving Envoys lower the allegiance; at 0 the village changes hands and one Envoy stays there.
        Conquest conquest = null;
        Village homeOfAttack = villages.findById(attack.getHomeVillageId()).orElse(null);
        Long attackerPlayerId = homeOfAttack == null ? null : homeOfAttack.getPlayerId();
        long envoys = survivors.getOrDefault(UnitType.ENVOY, 0L);
        if (result.attackerWon() && envoys > 0 && attackerPlayerId != null
                && !attackerPlayerId.equals(target.getPlayerId())) {
            double before = target.allegiance(config, at, world.allegiancePace());
            double after = before - ConquestRules.drop(config, envoys, () -> ThreadLocalRandom.current().nextDouble());
            boolean conquered = after <= 0;
            if (conquered) {
                previousOwner = target.getPlayerId();
                target.setPlayerId(attackerPlayerId);
                if (target.getName() == null || target.getName().isBlank()) {
                    // Unowned villages have no name; the new owner can rename it in the Keep.
                    players.findById(attackerPlayerId)
                            .ifPresent(p -> target.rename(VillageNames.fallback(p.getName())));
                }
                target.setAllegiance(config.conquest().allegianceAfterConquest(), at);
                survivors.merge(UnitType.ENVOY, -1L, Long::sum);
                survivors.values().removeIf(c -> c <= 0);
                closeOffers(target);
                fitGranary(target, config);
            } else {
                target.setAllegiance(after, at);
            }
            conquest = new Conquest((int) Math.floor(before),
                    conquered ? (int) config.conquest().allegianceAfterConquest() : (int) Math.max(0, Math.floor(after)),
                    conquered);
        }

        Resources loot = Resources.ZERO;
        long carry = config.carryCapacity(survivors);
        if (!survivors.isEmpty()) {
            loot = LootRules.take(target.getResources(), carry);
            target.setResources(target.getResources().minus(loot), target.getResourcesAt());
            Village homeVillage = villages.findById(attack.getHomeVillageId()).orElseThrow();
            double distance = MapRules.distance(target.getX(), target.getY(), homeVillage.getX(), homeVillage.getY());
            Instant back = at.plusSeconds(config.travelSeconds(survivors.keySet(), distance, world.unitPace()));
            movements.save(new Movement(world.getId(), Movement.Kind.RETURN, homeVillage.getId(), target.getId(),
                    homeVillage.getId(), survivors, loot, at, back));
            events.save(new GameEvent(world.getId(), GameEvent.Type.MOVEMENT_ARRIVED, homeVillage.getId(), back, at));
        }

        VillageRef attackerRef = loader.ref(attack.getHomeVillageId());
        VillageRef defenderRef = loader.ref(target.getId());
        BattleReport full = new BattleReport(attackerRef, defenderRef, result.attackerWon(),
                byKey(attackers), byKey(result.attackerLosses()), byKey(defenders), byKey(defenderLost),
                loot, carry, rampart, siege, conquest);
        boolean anyBack = !survivors.isEmpty() || (conquest != null && conquest.conquered());
        BattleReport attackerView = !anyBack
                ? new BattleReport(attackerRef, defenderRef, false, full.attackerSent(), full.attackerLost(),
                        null, null, loot, carry, rampart, null, null)
                : full;

        Long attackerPlayer = villages.findById(attack.getHomeVillageId()).map(Village::getPlayerId).orElse(null);
        if (attackerPlayer != null) {
            reports.create(world.getId(), attackerPlayer, result.attackerWon() ? "attack_won" : "attack_lost", at,
                    attackerView);
        }
        Long defenderPlayer = conquest != null && conquest.conquered() ? previousOwner : target.getPlayerId();
        if (defenderPlayer != null) {
            reports.create(world.getId(), defenderPlayer, result.attackerWon() ? "defense_lost" : "defense_won",
                    at, full);
        }
        return conquest != null && conquest.conquered();
    }

    /**
     * A conquered village (barbarian ones grew at random) may hold more buildings than its Granary feeds: raise
     * the Granary so the new owner starts within the population cap.
     */
    private static void fitGranary(Village village, GameConfig config) {
        int granary = NpcRules.granaryToFit(config, village.getBuildings(), village.bonusDef(config),
                config.populationOfUnits(village.getUnits()));
        if (granary > village.level(BuildingType.GRANARY)) {
            village.setLevel(BuildingType.GRANARY, granary);
            village.setPoints(config.villagePoints(village.getBuildings()));
        }
    }

    /** A conquered village's open offers close; their goods stay in the village for the new owner. */
    private void closeOffers(Village village) {
        for (MarketOffer offer : offers.findByVillageIdOrderByIdAsc(village.getId())) {
            village.setResources(village.getResources().plus(offer.sold(offer.getLots())), village.getResourcesAt());
            offers.delete(offer);
        }
    }
}
