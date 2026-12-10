package dk.game.army;

import dk.game.common.GameException;
import dk.game.event.GameEvent;
import dk.game.event.GameEventRepository;
import dk.game.rules.BuildingType;
import dk.game.rules.GameConfig;
import dk.game.rules.MapRules;
import dk.game.rules.Resources;
import dk.game.rules.UnitType;
import dk.game.village.Village;
import dk.game.village.VillageRepository;
import dk.game.village.VillageService;
import dk.game.village.VillageView;
import dk.game.world.Player;
import dk.game.world.PlayerRepository;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sending attacks and support, and calling support back home. */
@Service
public class ArmyService {

    private final VillageService villageService;
    private final VillageRepository villages;
    private final PlayerRepository players;
    private final MovementRepository movements;
    private final StationRepository stations;
    private final GameEventRepository events;

    public ArmyService(VillageService villageService, VillageRepository villages, PlayerRepository players,
                       MovementRepository movements, StationRepository stations, GameEventRepository events) {
        this.villageService = villageService;
        this.villages = villages;
        this.players = players;
        this.movements = movements;
        this.stations = stations;
        this.events = events;
    }

    @Transactional
    public VillageView send(long accountId, long villageId, Movement.Kind kind, int x, int y,
                            Map<String, Long> unitsByKey, BuildingType siegeTarget) {
        if (kind == Movement.Kind.RETURN) {
            throw GameException.badRequest("invalid_input");
        }
        Map<UnitType, Long> units = parseUnits(unitsByKey);
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        Village origin = s.village();
        units.forEach((type, count) -> {
            if (origin.units(type) < count) {
                throw GameException.conflict("not_enough_units");
            }
        });

        Village target = villages.findByWorldIdAndXAndY(origin.getWorldId(), x, y)
                .orElseThrow(() -> GameException.notFound("target_not_found"));
        if (target.getId().equals(origin.getId())) {
            throw GameException.conflict("cannot_target_self");
        }
        Instant now = s.now();
        if (kind == Movement.Kind.ATTACK) {
            if (target.getPlayerId() != null && target.getPlayerId().equals(origin.getPlayerId())) {
                throw GameException.conflict("cannot_attack_own");
            }
            if (target.getPlayerId() != null) {
                Player defender = players.findById(target.getPlayerId()).orElseThrow();
                if (defender.isProtectedAt(now)) {
                    throw GameException.conflict("target_protected");
                }
            }
            // Attacking others ends your own beginner protection.
            players.findById(origin.getPlayerId()).ifPresent(p -> p.endProtection(now));
        }

        GameConfig config = s.config();
        double distance = MapRules.distance(origin.getX(), origin.getY(), target.getX(), target.getY());
        if (units.containsKey(UnitType.ENVOY) && distance > config.conquest().maxDistance()) {
            throw GameException.conflict("envoy_too_far");
        }
        Instant arrives = now.plusSeconds(config.travelSeconds(units.keySet(), distance, s.world().unitPace()));
        units.forEach((type, count) -> origin.addUnits(type, -count));
        Movement movement = new Movement(origin.getWorldId(), kind, origin.getId(), origin.getId(), target.getId(),
                units, Resources.ZERO, now, arrives);
        if (kind == Movement.Kind.ATTACK) {
            movement.setSiegeTarget(siegeTarget);
        }
        movements.save(movement);
        events.save(new GameEvent(origin.getWorldId(), GameEvent.Type.MOVEMENT_ARRIVED, target.getId(), arrives, now));
        return VillageService.toView(villageService.reloadArmy(s));
    }

    /**
     * Sends support troops home. Works both for the owner of the troops (calling them back) and for the
     * village they stand in (sending them away).
     */
    @Transactional
    public VillageView sendHome(long accountId, long villageId, long stationId) {
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        Station station = stations.findById(stationId)
                .filter(st -> st.getHomeVillageId() == villageId || st.getHostVillageId() == villageId)
                .orElseThrow(() -> GameException.notFound("station_not_found"));
        if (station.getHostVillageId() != villageId) {
            // Bring the host up to date first: a battle there before now may have killed these troops.
            villageService.lockAndSettle(station.getHostVillageId(), s.now());
            station = stations.findById(stationId).orElseThrow(() -> GameException.notFound("station_not_found"));
        }
        Village host = villages.findById(station.getHostVillageId()).orElseThrow();
        Village home = villages.findById(station.getHomeVillageId()).orElseThrow();
        Map<UnitType, Long> units = station.getUnits();
        double distance = MapRules.distance(host.getX(), host.getY(), home.getX(), home.getY());
        Instant arrives = s.now().plusSeconds(s.config().travelSeconds(units.keySet(), distance, s.world().unitPace()));
        movements.save(new Movement(home.getWorldId(), Movement.Kind.RETURN, home.getId(), host.getId(), home.getId(),
                units, Resources.ZERO, s.now(), arrives));
        events.save(new GameEvent(home.getWorldId(), GameEvent.Type.MOVEMENT_ARRIVED, home.getId(), arrives, s.now()));
        stations.delete(station);
        stations.flush();
        return VillageService.toView(villageService.reloadArmy(s));
    }

    private static Map<UnitType, Long> parseUnits(Map<String, Long> unitsByKey) {
        Map<UnitType, Long> units = new EnumMap<>(UnitType.class);
        if (unitsByKey != null) {
            unitsByKey.forEach((key, count) -> {
                UnitType type;
                try {
                    type = UnitType.fromKey(key);
                } catch (IllegalArgumentException e) {
                    throw GameException.badRequest("unknown_unit");
                }
                if (count == null || count < 0) {
                    throw GameException.badRequest("invalid_count");
                }
                if (count > 0) {
                    units.put(type, count);
                }
            });
        }
        if (units.isEmpty()) {
            throw GameException.badRequest("no_units");
        }
        return units;
    }
}
