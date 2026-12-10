package dk.game.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.Map;
import org.junit.jupiter.api.Test;

class GameConfigTest {

    private final GameConfig config = GameConfig.loadDefault();

    @Test
    void loadsEveryBuilding() {
        for (BuildingType type : BuildingType.values()) {
            assertThat(config.building(type)).as(type.key()).isNotNull();
        }
        assertThat(config.version()).isEqualTo("default-1");
    }

    @Test
    void upgradeCostGrowsByFactorAndRoundsDown() {
        assertThat(config.upgradeCost(BuildingType.SAWMILL, 1)).isEqualTo(Resources.of(50, 60, 40));
        // 50 * 1.25 = 62.5 -> 62
        assertThat(config.upgradeCost(BuildingType.SAWMILL, 2)).isEqualTo(Resources.of(62, 75, 50));
    }

    @Test
    void keepLevelAndWorldSpeedShortenBuildTime() {
        long base = config.buildSeconds(BuildingType.SAWMILL, 1, 0, 1.0);
        assertThat(base).isEqualTo(600);
        assertThat(config.buildSeconds(BuildingType.SAWMILL, 1, 1, 1.0)).isEqualTo(570);
        assertThat(config.buildSeconds(BuildingType.SAWMILL, 1, 0, 2.0)).isEqualTo(300);
    }

    @Test
    void startVillageProducesThirtyOfEachPerHour() {
        Map<BuildingType, Integer> levels = config.startBuildings();
        assertThat(config.productionPerHour(levels, 1.0)).isEqualTo(Resources.of(30, 30, 30));
        assertThat(config.productionPerHour(levels, 3.0)).isEqualTo(Resources.of(90, 90, 90));
    }

    @Test
    void capacityAndPopulationForStartVillage() {
        Map<BuildingType, Integer> levels = config.startBuildings();
        assertThat(config.storageCapacity(levels)).isEqualTo(1000);
        assertThat(config.populationCap(levels)).isEqualTo(240);
        // keep 5 + sawmill 5 + quarry 10 + mine 10
        assertThat(config.populationUsed(levels)).isEqualTo(30);
    }

    @Test
    void populationPerLevelGrows() {
        assertThat(config.populationForLevel(BuildingType.QUARRY, 1)).isEqualTo(10);
        // 10 * 1.14 = 11.4 -> 11
        assertThat(config.populationForLevel(BuildingType.QUARRY, 2)).isEqualTo(11);
        assertThat(config.populationForLevel(BuildingType.STOREHOUSE, 5)).isZero();
        assertThat(config.buildQueueSize()).isEqualTo(2);
    }

    @Test
    void missingBuildingLevelProducesNothing() {
        assertThat(config.productionPerHour(Map.of(), 1.0)).isEqualTo(Resources.ZERO);
        assertThat(config.building(BuildingType.SAWMILL).production().at(30)).isCloseTo(2370, within(30.0));
    }

    @Test
    void buildingEffectsPerLevel() {
        GameConfig config = GameConfig.loadDefault();
        assertThat(config.effectAt(BuildingType.SAWMILL, 1, 1)).isEqualTo(30);
        assertThat(config.effectAt(BuildingType.STOREHOUSE, 1, 1)).isEqualTo(1000);
        assertThat(config.effectAt(BuildingType.GRANARY, 1, 1)).isEqualTo(240);
        assertThat(config.effectAt(BuildingType.KEEP, 1, 1)).isCloseTo(95, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(config.effectAt(BuildingType.BARRACKS, 1, 1)).isEqualTo(100);
        assertThat(config.effectAt(BuildingType.RAMPART, 4, 1)).isCloseTo(20, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(GameConfig.effectKey(BuildingType.MINE)).isEqualTo("production_per_hour");
    }
}
