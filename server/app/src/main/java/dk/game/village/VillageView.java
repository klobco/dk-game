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
        Instant serverTime) {

    public record Population(long used, long cap) {
    }

    /** {@code nextCost} and {@code nextBuildSeconds} are null when the building is at max level. */
    public record Building(String key, int level, int maxLevel, Resources nextCost, Long nextBuildSeconds,
                           List<Requirement> missingRequirements) {
    }

    public record Requirement(String building, int level) {
    }
}
