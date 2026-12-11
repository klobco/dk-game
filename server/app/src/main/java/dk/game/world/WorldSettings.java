package dk.game.world;

import java.time.Instant;

/**
 * Everything an admin sets on a world. Speeds are multipliers on the balance data: {@code speed} scales the whole
 * world, each other speed only its own part (effective value = speed x that multiplier).
 * Densities are percent of the map's tiles; NPC villages grow on the schedule in the balance data
 * ({@code npc.growthDays}) times {@code npcGrowthSpeed} until they reach {@code npcMaxPoints} (0 = no growth).
 */
public record WorldSettings(
        String name,
        double speed,
        double unitSpeed,
        double recruitSpeed,
        double buildSpeed,
        double productionSpeed,
        double traderSpeed,
        double researchSpeed,
        double allegianceSpeed,
        double crownCost,
        int beginnerProtectionHours,
        int mapSize,
        String configVersion,
        boolean openForJoin,
        Instant startsAt,
        Instant endsAt,
        double barbarianDensity,
        double bonusDensity,
        double npcGrowthSpeed,
        int npcMaxPoints) {
}
