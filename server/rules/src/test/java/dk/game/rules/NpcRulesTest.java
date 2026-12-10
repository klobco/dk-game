package dk.game.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NpcRulesTest {

    private final GameConfig config = GameConfig.loadDefault();

    @Test
    void growsOnlyWeightedBuildingsAndRepeatsForTheSameSeed() {
        Map<BuildingType, Integer> levels = new HashMap<>(config.npc().buildings());
        BuildingType first = NpcRules.nextGrowth(config, levels, 42).orElseThrow();
        assertThat(NpcRules.nextGrowth(config, levels, 42)).contains(first);
        assertThat(config.npc().growthWeights().get(first)).isPositive();
        for (long seed = 0; seed < 200; seed++) {
            BuildingType b = NpcRules.nextGrowth(config, levels, seed).orElseThrow();
            assertThat(config.npc().growthWeights().getOrDefault(b, 0)).isPositive();
        }
    }

    @Test
    void stopsWhenEverythingIsAtMaximum() {
        Map<BuildingType, Integer> levels = new EnumMap<>(BuildingType.class);
        for (BuildingType b : BuildingType.values()) {
            levels.put(b, config.building(b).maxLevel());
        }
        assertThat(NpcRules.nextGrowth(config, levels, 1)).isEmpty();
    }
}
