package dk.game.rules;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Barbarian and bonus villages: generated when a world starts and growing slowly on their own.
 *
 * @param buildings      building levels they start with
 * @param resources      resources they start with
 * @param growthWeights  how likely each building is to be the one that grows one level (0 = never)
 * @param growthDays     days between two growth steps in week 1, 2, 3... of the world; the last value stays for
 *                       good (divided by the world speed and its NPC growth multiplier)
 * @param bonuses        the bonus kinds a bonus village can have, by key
 */
public record NpcSettings(Map<BuildingType, Integer> buildings, Resources resources,
                          Map<BuildingType, Integer> growthWeights, List<Double> growthDays,
                          Map<String, BonusDef> bonuses) {

    public NpcSettings {
        if (growthDays == null || growthDays.isEmpty() || growthDays.stream().anyMatch(d -> d == null || d <= 0)) {
            throw new IllegalArgumentException("npc.growthDays needs at least one positive value");
        }
        growthDays = List.copyOf(growthDays);
        buildings = new EnumMap<>(buildings);
        growthWeights = new EnumMap<>(growthWeights);
        bonuses = new LinkedHashMap<>(bonuses);
        if (bonuses.isEmpty()) {
            throw new IllegalArgumentException("npc.bonuses needs at least one bonus");
        }
    }

    public BonusDef bonus(String key) {
        return key == null ? BonusDef.NONE : bonuses.getOrDefault(key, BonusDef.NONE);
    }
}
