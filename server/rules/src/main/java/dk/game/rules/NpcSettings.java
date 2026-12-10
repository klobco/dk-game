package dk.game.rules;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Barbarian and bonus villages: generated when a world starts and growing slowly on their own.
 *
 * @param buildings      building levels they start with
 * @param resources      resources they start with
 * @param growthWeights  how likely each building is to be the one that grows one level (0 = never)
 * @param bonuses        the bonus kinds a bonus village can have, by key
 */
public record NpcSettings(Map<BuildingType, Integer> buildings, Resources resources,
                          Map<BuildingType, Integer> growthWeights, Map<String, BonusDef> bonuses) {

    public NpcSettings {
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
