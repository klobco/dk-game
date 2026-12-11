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
    void upgradeCostGrowsByFactorPerResourceAndRounds() {
        assertThat(config.upgradeCost(BuildingType.SAWMILL, 1)).isEqualTo(Resources.of(50, 60, 40));
        // 50 * 1.25 = 62.5 -> 63, 60 * 1.275 = 76.5 -> 77, 40 * 1.245 = 49.8 -> 50
        assertThat(config.upgradeCost(BuildingType.SAWMILL, 2)).isEqualTo(Resources.of(63, 77, 50));
    }

    @Test
    void storehouseHoldsFourHundredThousandAtTheTop() {
        int max = config.building(BuildingType.STOREHOUSE).maxLevel();
        assertThat(config.storageCapacity(Map.of(BuildingType.STOREHOUSE, max))).isEqualTo(400_000);
        assertThat(config.populationCap(Map.of(BuildingType.GRANARY, 30))).isEqualTo(24_000);
    }

    @Test
    void worldMultipliersScaleCostsAndStorage() {
        GameConfig scaled = config.scaled(1.5, 2, 1.1);
        assertThat(config.scaled(1, 1, 1)).isSameAs(config);
        assertThat(scaled.upgradeCost(BuildingType.SAWMILL, 1)).isEqualTo(Resources.of(75, 90, 60));
        assertThat(scaled.unit(UnitType.PIKEMAN).cost())
                .isEqualTo(config.unit(UnitType.PIKEMAN).cost().times(2));
        assertThat(scaled.storageCapacity(Map.of(BuildingType.STOREHOUSE, 30))).isEqualTo(440_000);
        // Untouched: the Granary and unit speeds.
        assertThat(scaled.populationCap(Map.of(BuildingType.GRANARY, 30))).isEqualTo(24_000);
        assertThat(scaled.unit(UnitType.SCOUT).minutesPerTile()).isEqualTo(config.unit(UnitType.SCOUT).minutesPerTile());
    }

    @Test
    void keepLevelAndWorldSpeedShortenBuildTime() {
        // 900 * 1.18 * 1.2^-13 = 99.3
        long base = config.buildSeconds(BuildingType.SAWMILL, 1, 0, 1.0);
        assertThat(base).isEqualTo(99);
        assertThat(config.buildSeconds(BuildingType.SAWMILL, 1, 1, 1.0)).isEqualTo(94);
        assertThat(config.buildSeconds(BuildingType.SAWMILL, 1, 0, 2.0)).isEqualTo(50);
    }

    @Test
    void firstLevelsBuildQuicklyThenTimesGrowByTheFactor() {
        assertThat(config.buildSeconds(BuildingType.SAWMILL, 2, 0, 1.0)).isEqualTo(99);
        // exponent 2 - 14/2 = -5: 900 * 1.18 * 1.2^-5 = 426.8
        assertThat(config.buildSeconds(BuildingType.SAWMILL, 3, 0, 1.0)).isEqualTo(427);
        // exponent 9 - 14/9: 4126.5
        assertThat(config.buildSeconds(BuildingType.SAWMILL, 10, 0, 1.0)).isEqualTo(4127);
        long l20 = config.buildSeconds(BuildingType.SAWMILL, 20, 0, 1.0);
        long l21 = config.buildSeconds(BuildingType.SAWMILL, 21, 0, 1.0);
        assertThat((double) l21 / l20).isCloseTo(1.2, within(0.01));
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
