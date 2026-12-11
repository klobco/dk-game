package dk.game.rules;

import java.time.Duration;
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

    /**
     * Time from one growth step to the next for a step taken {@code sinceStart} after the world started. Week 1
     * uses the first value of {@code npc.growthDays}, week 2 the second and so on; the last one stays for good.
     * Weeks are calendar weeks; the world speed and the world's NPC growth multiplier shorten the interval.
     */
    public static Duration growthInterval(NpcSettings npc, Duration sinceStart, double speed, double growthSpeed) {
        long week = Math.max(0, sinceStart.toMillis()) / Duration.ofDays(7).toMillis();
        double days = npc.growthDays().get((int) Math.min(week, npc.growthDays().size() - 1));
        long millis = Math.round(days * Duration.ofDays(1).toMillis() / (speed * growthSpeed));
        return Duration.ofMillis(Math.max(Duration.ofMinutes(1).toMillis(), millis));
    }

    private static boolean canGrow(GameConfig config, Map<BuildingType, Integer> levels, BuildingType type) {
        return levels.getOrDefault(type, 0) < config.building(type).maxLevel();
    }
}
