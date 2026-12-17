package dk.game.village;

import dk.game.army.VillageRef;
import dk.game.rules.Resources;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * What the village screen needs. The client keeps counting resources up from {@code resources} using
 * {@code productionPerHour} until {@code storageCapacity}, starting at {@code serverTime}.
 */
public record VillageView(
        long id,
        long worldId,
        Long playerId,
        String name,
        int x,
        int y,
        Resources resources,
        Resources productionPerHour,
        double storageCapacity,
        Population population,
        List<Building> buildings,
        List<QueuedBuild> buildQueue,
        int buildQueueSize,
        List<Unit> units,
        List<QueuedRecruit> recruitQueue,
        List<MovementView> movements,
        List<StationView> stationedHere,
        List<StationView> stationedAway,
        long unreadReports,
        long unreadMessages,
        long tribeNotices,
        Instant protectedUntil,
        long points,
        int allegiance,
        String bonus,
        Instant serverTime) {

    /** {@code used} = {@code buildings} + {@code units} (at home, away and in training). */
    public record Population(long used, long cap, long buildings, long units) {
    }

    /**
     * One building. {@code queuedLevel} is the level after every queued order finishes; the next order
     * upgrades to {@code queuedLevel + 1} for {@code nextCost}. {@code blockedBy} is an error code
     * (for example {@code queue_full}) when the next upgrade can't be ordered for a reason other than resources.
     * {@code nextPopulation} is the extra population the next upgrade uses.
     */
    public record Building(String key, int level, int queuedLevel, int maxLevel, Resources nextCost,
                           Long nextBuildSeconds, Long nextPopulation, List<Requirement> missingRequirements, String blockedBy) {
    }

    public record Requirement(String building, int level) {
    }

    public record QueuedBuild(long id, String building, int targetLevel, Instant startsAt, Instant finishesAt) {
    }

    /**
     * One unit type with its stats. {@code home} units can be used now; {@code training} are still in the
     * recruit queue. {@code recruitMillis} is the time for one unit at the current building level (null when
     * the building is not built). {@code techLevel} is the Smithy level (0 = not researched). {@code blockedBy}
     * is {@code building_too_low} or {@code not_researched} when it can't be trained yet.
     */
    public record Unit(String key, String building, int requiredLevel, long home, long training, Resources cost,
                       int population, Long recruitMillis, String unitClass, int attack, int defenseInfantry,
                       int defenseCavalry, double minutesPerTile, int carry, int techLevel, String blockedBy) {
    }

    /**
     * A batch in training. The client shows {@code min(count, floor((now - startsAt) / perUnitMillis))} units
     * ready (at most {@code count}), counting with the server clock.
     */
    public record QueuedRecruit(long id, String building, String unit, int count, int done, long perUnitMillis,
                                Instant startsAt, Instant finishesAt) {
    }

    /**
     * Troops on the way. {@code direction} is {@code outgoing} (this village's attack or support),
     * {@code returning} (coming home) or {@code incoming} (another village's army coming here). The units of
     * an incoming army are hidden ({@code null}); {@code loot} is set only for returning troops.
     */
    public record MovementView(long id, String kind, String direction, VillageRef from, VillageRef to,
                               Instant departsAt, Instant arrivesAt, Map<String, Long> units, Resources loot) {
    }

    /** Support troops: in {@code stationedHere} {@code village} is where they come from, otherwise where they stand. */
    public record StationView(long id, VillageRef village, Map<String, Long> units) {
    }
}
