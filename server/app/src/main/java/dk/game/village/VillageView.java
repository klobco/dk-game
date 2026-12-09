package dk.game.village;

import dk.game.rules.Resources;
import java.time.Instant;
import java.util.List;

/**
 * What the village screen needs. The client keeps counting resources up from {@code resources} using
 * {@code productionPerHour} until {@code storageCapacity}, starting at {@code serverTime}.
 */
public record VillageView(
        long id,
        long worldId,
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
        Instant serverTime) {

    public record Population(long used, long cap) {
    }

    /**
     * One building. {@code queuedLevel} is the level after every queued order finishes; the next order
     * upgrades to {@code queuedLevel + 1} for {@code nextCost}. {@code blockedBy} is an error code
     * (for example {@code queue_full}) when the next upgrade can't be ordered for a reason other than resources.
     */
    public record Building(String key, int level, int queuedLevel, int maxLevel, Resources nextCost,
                           Long nextBuildSeconds, List<Requirement> missingRequirements, String blockedBy) {
    }

    public record Requirement(String building, int level) {
    }

    public record QueuedBuild(long id, String building, int targetLevel, Instant startsAt, Instant finishesAt) {
    }
}
