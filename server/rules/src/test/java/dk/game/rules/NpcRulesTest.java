package dk.game.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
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
    void neverGrowsBeyondWhatTheGranaryFeeds() {
        for (long village = 1; village <= 20; village++) {
            Map<BuildingType, Integer> levels = new HashMap<>(config.npc().buildings());
            for (int step = 0; step < 300; step++) {
                var grows = NpcRules.nextGrowth(config, levels, BonusDef.NONE, village * 7919L + step);
                if (grows.isEmpty()) {
                    break;
                }
                levels.merge(grows.get(), 1, Integer::sum);
                assertThat(config.populationUsed(levels)).isLessThanOrEqualTo(config.populationCap(levels));
            }
        }
    }

    @Test
    void growsTheGranaryFirstWhenAVillageIsAlreadyOverItsCap() {
        Map<BuildingType, Integer> levels = new HashMap<>(config.npc().buildings());
        levels.put(BuildingType.GRANARY, 1);
        levels.put(BuildingType.SAWMILL, 20);
        levels.put(BuildingType.QUARRY, 20);
        levels.put(BuildingType.MINE, 20);
        assertThat(config.populationUsed(levels)).isGreaterThan(config.populationCap(levels));
        for (long seed = 0; seed < 50; seed++) {
            assertThat(NpcRules.nextGrowth(config, levels, BonusDef.NONE, seed)).contains(BuildingType.GRANARY);
        }
    }

    @Test
    void granaryToFitRaisesTheGranaryOnlyAsFarAsNeeded() {
        Map<BuildingType, Integer> levels = new HashMap<>(config.npc().buildings());
        levels.put(BuildingType.GRANARY, 1);
        levels.put(BuildingType.SAWMILL, 20);
        levels.put(BuildingType.QUARRY, 20);
        levels.put(BuildingType.MINE, 20);
        int fit = NpcRules.granaryToFit(config, levels, BonusDef.NONE, 0);
        assertThat(fit).isGreaterThan(1);
        levels.put(BuildingType.GRANARY, fit);
        assertThat(config.populationUsed(levels)).isLessThanOrEqualTo(config.populationCap(levels));
        levels.put(BuildingType.GRANARY, fit - 1);
        assertThat(config.populationUsed(levels)).isGreaterThan(config.populationCap(levels));
        levels.put(BuildingType.GRANARY, fit + 3);
        assertThat(NpcRules.granaryToFit(config, levels, BonusDef.NONE, 0)).isEqualTo(fit + 3);
    }

    @Test
    void stopsWhenEverythingIsAtMaximum() {
        Map<BuildingType, Integer> levels = new EnumMap<>(BuildingType.class);
        for (BuildingType b : BuildingType.values()) {
            levels.put(b, config.building(b).maxLevel());
        }
        assertThat(NpcRules.nextGrowth(config, levels, 1)).isEmpty();
    }

    @Test
    void growsSlowerInTheFirstWeeksThenEveryTwoDays() {
        NpcSettings npc = config.npc();
        assertThat(NpcRules.growthInterval(npc, Duration.ZERO, 1, 1)).isEqualTo(Duration.ofDays(4));
        assertThat(NpcRules.growthInterval(npc, Duration.ofDays(6), 1, 1)).isEqualTo(Duration.ofDays(4));
        assertThat(NpcRules.growthInterval(npc, Duration.ofDays(7), 1, 1)).isEqualTo(Duration.ofDays(3));
        assertThat(NpcRules.growthInterval(npc, Duration.ofDays(14), 1, 1)).isEqualTo(Duration.ofDays(2));
        assertThat(NpcRules.growthInterval(npc, Duration.ofDays(200), 1, 1)).isEqualTo(Duration.ofDays(2));
        // World speed and the world's growth multiplier both shorten it.
        assertThat(NpcRules.growthInterval(npc, Duration.ofDays(14), 2, 2)).isEqualTo(Duration.ofHours(12));
        // Before the world starts it counts as week 1.
        assertThat(NpcRules.growthInterval(npc, Duration.ofDays(-3), 1, 1)).isEqualTo(Duration.ofDays(4));
    }

    @Test
    void storehouseAndResourcesGrowMostOften() {
        Map<BuildingType, Integer> w = config.npc().growthWeights();
        for (BuildingType top : new BuildingType[] {BuildingType.STOREHOUSE, BuildingType.SAWMILL, BuildingType.QUARRY,
                BuildingType.MINE}) {
            assertThat(w.get(top)).isGreaterThan(w.get(BuildingType.KEEP)).isGreaterThan(w.get(BuildingType.GRANARY));
        }
    }
}
