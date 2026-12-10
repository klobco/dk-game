package dk.game.rules;

import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;

/** How villages without an owner grow: one building level at a time, chosen by the weights in {@code npc}. */
public final class NpcRules {

    private NpcRules() {
    }

    /**
     * The building that grows next, or empty when every weighted building is at its maximum. The choice is
     * random but repeatable: the same village at the same step always picks the same building.
     */
    public static Optional<BuildingType> nextGrowth(GameConfig config, Map<BuildingType, Integer> levels, long seed) {
        int total = 0;
        for (Map.Entry<BuildingType, Integer> w : config.npc().growthWeights().entrySet()) {
            if (canGrow(config, levels, w.getKey())) {
                total += Math.max(0, w.getValue());
            }
        }
        if (total == 0) {
            return Optional.empty();
        }
        int pick = new SplittableRandom(seed).nextInt(total);
        for (Map.Entry<BuildingType, Integer> w : config.npc().growthWeights().entrySet()) {
            if (!canGrow(config, levels, w.getKey())) {
                continue;
            }
            pick -= Math.max(0, w.getValue());
            if (pick < 0) {
                return Optional.of(w.getKey());
            }
        }
        return Optional.empty();
    }

    private static boolean canGrow(GameConfig config, Map<BuildingType, Integer> levels, BuildingType type) {
        return levels.getOrDefault(type, 0) < config.building(type).maxLevel();
    }
}
