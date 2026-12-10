package dk.game.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class RecruitRulesTest {

    private final GameConfig config = GameConfig.loadDefault();

    @Test
    void everyUnitHasStatsAndIsTrainedInATrainingBuilding() {
        for (UnitType type : UnitType.values()) {
            UnitDef def = config.unit(type);
            assertThat(def).as(type.key()).isNotNull();
            assertThat(def.building()).isIn(BuildingType.BARRACKS, BuildingType.STABLES, BuildingType.WORKSHOP,
                    BuildingType.MANOR);
            assertThat(def.population()).isPositive();
        }
    }

    @Test
    void higherBuildingLevelTrainsFaster() {
        assertThat(config.recruitMillisPerUnit(UnitType.SHIELDBEARER, 1, 1.0)).isEqualTo(540_000);
        // 540 s * 0.94
        assertThat(config.recruitMillisPerUnit(UnitType.SHIELDBEARER, 2, 1.0)).isEqualTo(507_600);
        assertThat(config.recruitMillisPerUnit(UnitType.SHIELDBEARER, 1, 2.0)).isEqualTo(270_000);
    }

    @Test
    void unitsUsePopulation() {
        assertThat(config.populationOfUnits(Map.of(UnitType.SHIELDBEARER, 10L, UnitType.OUTRIDER, 2L))).isEqualTo(18);
    }
}
