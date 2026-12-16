package dk.game.rules;

import java.time.Duration;
import java.util.EnumMap;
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
        return nextGrowth(config, levels, BonusDef.NONE, seed);
    }

    /**
     * Like {@link #nextGrowth(GameConfig, Map, long)}, but only levels the Granary can feed: a building grows
     * only when the population of all buildings after it still fits the population cap after it. When nothing
     * else fits, the Granary grows (if it can).
     */
    public static Optional<BuildingType> nextGrowth(GameConfig config, Map<BuildingType, Integer> levels,
            BonusDef bonus, long seed) {
        Optional<BuildingType> pick = pick(config, levels, bonus, seed);
        if (pick.isEmpty() && levels.getOrDefault(BuildingType.GRANARY, 0) < config.building(BuildingType.GRANARY).maxLevel()) {
            return Optional.of(BuildingType.GRANARY);
        }
        return pick;
    }

    /**
     * The lowest Granary level, at least the current one, at which the buildings plus {@code otherUsed}
     * (units) fit the population cap; the top level when even that is not enough.
     */
    public static int granaryToFit(GameConfig config, Map<BuildingType, Integer> levels, BonusDef bonus, long otherUsed) {
        Map<BuildingType, Integer> after = new EnumMap<>(BuildingType.class);
        after.putAll(levels);
        int level = levels.getOrDefault(BuildingType.GRANARY, 0);
        int max = config.building(BuildingType.GRANARY).maxLevel();
        while (level < max) {
            after.put(BuildingType.GRANARY, level);
            if (config.populationUsed(after) + otherUsed <= config.populationCap(after, bonus)) {
                break;
            }
            level++;
        }
        return level;
    }

    private static Optional<BuildingType> pick(GameConfig config, Map<BuildingType, Integer> levels, BonusDef bonus,
            long seed) {
        int total = 0;
        for (Map.Entry<BuildingType, Integer> w : config.npc().growthWeights().entrySet()) {
            if (canGrow(config, levels, bonus, w.getKey())) {
                total += Math.max(0, w.getValue());
            }
        }
        if (total == 0) {
            return Optional.empty();
        }
        int pick = new SplittableRandom(seed).nextInt(total);
        for (Map.Entry<BuildingType, Integer> w : config.npc().growthWeights().entrySet()) {
            if (!canGrow(config, levels, bonus, w.getKey())) {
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

    private static boolean canGrow(GameConfig config, Map<BuildingType, Integer> levels, BonusDef bonus,
            BuildingType type) {
        int next = levels.getOrDefault(type, 0) + 1;
        if (next > config.building(type).maxLevel()) {
            return false;
        }
        Map<BuildingType, Integer> after = new EnumMap<>(BuildingType.class);
        after.putAll(levels);
        after.put(type, next);
        return config.populationUsed(after) <= config.populationCap(after, bonus);
    }
}
